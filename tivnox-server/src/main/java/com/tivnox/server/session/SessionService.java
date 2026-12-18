package com.tivnox.server.session;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tivnox.server.audit.AuditWriter;
import com.tivnox.server.device.DeviceChanged;
import com.tivnox.server.identity.UserDirectory;
import com.tivnox.server.session.domain.Deadlines;
import com.tivnox.server.session.domain.SessionLimits;
import com.tivnox.server.session.domain.SessionState;
import com.tivnox.server.session.domain.SessionStateMachine;
import com.tivnox.server.shared.TimeScale;
import com.tivnox.server.session.infra.SessionStore;
import com.tivnox.server.session.infra.SessionStore.SessionRow;
import com.tivnox.server.shared.AfterCommit;
import com.tivnox.server.shared.ApiException;
import com.tivnox.server.shared.TenantContext;
import com.tivnox.server.shared.TenantGuc;
import com.tivnox.server.tenancy.EntitlementService;
import com.tivnox.server.tenancy.TenantSettings;

import io.micrometer.core.instrument.MeterRegistry;

@Service
public class SessionService {

    private static final Logger log = LoggerFactory.getLogger(SessionService.class);

    private final SessionStore store;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final TenantContext tenantContext;
    private final StationGate stations;
    private final CommandLog commands;
    private final UserDirectory users;
    private final TenantSettings settings;
    private final EntitlementService entitlements;
    private final AuditWriter audit;
    private final ApplicationEventPublisher events;
    private final ObjectMapper json;
    private final Clock clock;
    private final SessionStateMachine machine = new SessionStateMachine();
    private final MeterRegistry meters;
    private final TimeScale timeScale;
    private final int countdownSeconds;
    private final int expiredDisplaySeconds;
    private final int startExpirySeconds;

    public SessionService(
            SessionStore store,
            JdbcTemplate jdbc,
            TransactionTemplate transactions,
            TenantContext tenantContext,
            StationGate stations,
            CommandLog commands,
            UserDirectory users,
            TenantSettings settings,
            EntitlementService entitlements,
            AuditWriter audit,
            ApplicationEventPublisher events,
            ObjectMapper json,
            Clock clock,
            MeterRegistry meters,
            TimeScale timeScale,
            @Value("${tivnox.session.countdown-seconds}") int countdownSeconds,
            @Value("${tivnox.session.expired-display-seconds}") int expiredDisplaySeconds,
            @Value("${tivnox.session.start-expiry-seconds}") int startExpirySeconds) {
        this.store = store;
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.stations = stations;
        this.commands = commands;
        this.users = users;
        this.settings = settings;
        this.entitlements = entitlements;
        this.audit = audit;
        this.events = events;
        this.json = json;
        this.clock = clock;
        this.meters = meters;
        this.timeScale = timeScale;
        this.countdownSeconds = countdownSeconds;
        this.expiredDisplaySeconds = expiredDisplaySeconds;
        this.startExpirySeconds = startExpirySeconds;
    }

    public UUID start(UUID tenantId, UUID actorId, UUID stationId, int paidMinutes, int graceMinutes, String idempotencyKey, String ip) {
        checkKey(idempotencyKey);
        try {
            SessionLimits.paidMinutes(paidMinutes);
            SessionLimits.graceMinutes(graceMinutes);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
        }
        Outcome outcome = inTenant(tenantId, () -> {
            Optional<CommandLog.StoredCommand> existing = commands.findByKey(idempotencyKey);
            if (existing.isPresent()) {
                return replay(existing.get(), stationId, "SESSION_START");
            }
            entitlements.requireActivePlan(tenantId);
            stations.requireActive(stationId);
            if (store.findOpen(stationId).isPresent()) {
                throw new ApiException(HttpStatus.CONFLICT, "SESSION_ACTIVE", "A session is already active.");
            }
            int paidSeconds = SessionLimits.seconds(paidMinutes, timeScale.secondsPerMinute());
            int graceSeconds = SessionLimits.seconds(graceMinutes, timeScale.secondsPerMinute());
            Deadlines deadlines = Deadlines.compute(now(), countdownSeconds, paidSeconds, graceSeconds);
            UUID sessionId = UUID.randomUUID();
            try {
                store.insert(sessionId, tenantId, stationId, actorId, paidSeconds, graceSeconds, countdownSeconds,
                        deadlines.startAt(), deadlines.paidEndAt(), deadlines.lockAt());
            } catch (DataIntegrityViolationException exception) {
                if (constraint(exception, "sessions_one_open")) {
                    throw new ApiException(HttpStatus.CONFLICT, "SESSION_ACTIVE", "A session is already active.");
                }
                throw exception;
            }
            int finalWarning = settings.finalWarningEnabled(tenantId) ? 60 : 0;
            String payload = write(Map.of(
                    "cmd", "SESSION_START",
                    "session_id", sessionId.toString(),
                    "start_at", deadlines.startAt().toString(),
                    "paid_end_at", deadlines.paidEndAt().toString(),
                    "lock_at", deadlines.lockAt().toString(),
                    "countdown_seconds", countdownSeconds,
                    "final_warning_seconds", finalWarning));
            UUID commandId = insertCommand(tenantId, stationId, sessionId, actorId, "SESSION_START", idempotencyKey, payload,
                    deadlines.startAt().plusSeconds(startExpirySeconds));
            publish(tenantId, stationId);
            meters.counter("tivnox.session.transitions", "to", "STARTING").increment();
            log.info("session.started tenant={} station={} session={}", tenantId, stationId, sessionId);
            return new Outcome(commandId, true);
        });
        if (outcome.created()) {
            audit.record(tenantId, "USER", actorId, "SESSION_START", "session", outcome.commandId(), ip);
        }
        return outcome.commandId();
    }

    public UUID extend(UUID tenantId, UUID actorId, UUID stationId, int addMinutes, String idempotencyKey, String ip) {
        checkKey(idempotencyKey);
        try {
            SessionLimits.paidMinutes(addMinutes);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
        }
        Outcome outcome = inTenant(tenantId, () -> {
            Optional<CommandLog.StoredCommand> existing = commands.findByKey(idempotencyKey);
            if (existing.isPresent()) {
                return replay(existing.get(), stationId, "SESSION_EXTEND");
            }
            stations.requireActive(stationId);
            SessionRow open = store.findOpen(stationId)
                    .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "NO_SESSION", "There is no active session."));
            SessionState state = SessionState.valueOf(open.state());
            SessionStateMachine.Extension extension;
            try {
                extension = machine.extend(state, open.paidEndAt(), open.lockAt(), SessionLimits.seconds(addMinutes, timeScale.secondsPerMinute()),
                        open.extendedSeconds(), now());
            } catch (IllegalStateException exception) {
                throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", "The session cannot be extended in this state.");
            }
            store.updateProgress(open.id(), extension.state().name(), extension.paidEndAt(), extension.lockAt(),
                    (int) extension.extendedSeconds());
            String payload = write(Map.of(
                    "cmd", "SESSION_EXTEND",
                    "session_id", open.id().toString(),
                    "paid_end_at", extension.paidEndAt().toString(),
                    "lock_at", extension.lockAt().toString()));
            UUID commandId = insertCommand(tenantId, stationId, open.id(), actorId, "SESSION_EXTEND", idempotencyKey, payload, null);
            publish(tenantId, stationId);
            meters.counter("tivnox.session.transitions", "to", extension.state().name()).increment();
            return new Outcome(commandId, true);
        });
        if (outcome.created()) {
            audit.record(tenantId, "USER", actorId, "SESSION_EXTEND", "session", outcome.commandId(), ip);
        }
        return outcome.commandId();
    }

    public UUID lock(UUID tenantId, UUID actorId, UUID stationId, String idempotencyKey, String ip) {
        checkKey(idempotencyKey);
        Outcome outcome = inTenant(tenantId, () -> {
            Optional<CommandLog.StoredCommand> existing = commands.findByKey(idempotencyKey);
            if (existing.isPresent()) {
                return replay(existing.get(), stationId, "LOCK_NOW");
            }
            stations.requireActive(stationId);
            Optional<SessionRow> open = store.findOpen(stationId);
            UUID sessionId = null;
            if (open.isPresent()) {
                store.complete(open.get().id(), now(), "LOCKED_BY_USER");
                sessionId = open.get().id();
            }
            stations.setCommandedState(stationId, "LOCKED");
            String payload = write(Map.of("cmd", "LOCK_NOW", "reason", "LOCKED_BY_USER"));
            UUID commandId = insertCommand(tenantId, stationId, sessionId, actorId, "LOCK_NOW", idempotencyKey, payload, null);
            publish(tenantId, stationId);
            meters.counter("tivnox.session.transitions", "to", "LOCKED").increment();
            return new Outcome(commandId, true);
        });
        if (outcome.created()) {
            audit.record(tenantId, "USER", actorId, "LOCK", "station", stationId, ip);
        }
        return outcome.commandId();
    }

    public UUID release(UUID tenantId, UUID actorId, UUID stationId, String idempotencyKey, String ip) {
        checkKey(idempotencyKey);
        Outcome outcome = inTenant(tenantId, () -> {
            Optional<CommandLog.StoredCommand> existing = commands.findByKey(idempotencyKey);
            if (existing.isPresent()) {
                return replay(existing.get(), stationId, "RELEASE");
            }
            stations.requireActive(stationId);
            if (store.findOpen(stationId).isPresent()) {
                throw new ApiException(HttpStatus.CONFLICT, "SESSION_ACTIVE", "A session is already active.");
            }
            stations.setCommandedState(stationId, "RELEASED");
            String payload = write(Map.of("cmd", "RELEASE"));
            UUID commandId = insertCommand(tenantId, stationId, null, actorId, "RELEASE", idempotencyKey, payload, null);
            publish(tenantId, stationId);
            meters.counter("tivnox.session.transitions", "to", "RELEASED").increment();
            return new Outcome(commandId, true);
        });
        if (outcome.created()) {
            audit.record(tenantId, "USER", actorId, "RELEASE", "station", stationId, ip);
        }
        return outcome.commandId();
    }

    public Map<String, Object> history(UUID tenantId, UUID stationId, String cursor, int limit) {
        int size = Math.min(Math.max(limit, 1), 100);
        UUID cursorId = parseCursor(cursor);
        return inTenant(tenantId, () -> {
            stations.requireActive(stationId);
            if (cursorId != null && !store.exists(cursorId)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
            }
            List<SessionRow> rows = store.history(stationId, cursorId, size);
            List<Map<String, Object>> items = new ArrayList<>();
            for (SessionRow row : rows) {
                items.add(historyItem(row));
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("items", items);
            if (items.size() == size) {
                body.put("next_cursor", rows.get(rows.size() - 1).id().toString());
            }
            return body;
        });
    }

    public Optional<OpenSession> openWithin(UUID stationId) {
        return store.findOpen(stationId).map(this::toOpen);
    }

    public Snapshot snapshot(UUID tenantId, UUID stationId) {
        return inTenant(tenantId, () -> snapshotWithin(stationId));
    }

    public Snapshot snapshotWithin(UUID stationId) {
        return store.findOpen(stationId)
                .map(row -> new Snapshot(row.state(), toOpen(row).asMap()))
                .orElseGet(() -> new Snapshot(stations.commandedState(stationId), null));
    }

    public void reportDeviceState(UUID tenantId, UUID stationId, String state) {
        if (!"LOCKED".equals(state)) {
            return;
        }
        inTenant(tenantId, () -> {
            SessionRow open = store.findOpen(stationId).orElse(null);
            if (open != null && !now().isBefore(open.lockAt())) {
                applyRow(open);
            }
            return null;
        });
    }

    public void mirror() {
        for (SessionStore.Due due : store.due(now(), expiredDisplaySeconds)) {
            try {
                inTenant(due.tenantId(), () -> {
                    store.lock(due.id()).ifPresent(this::applyRow);
                    return null;
                });
            } catch (RuntimeException exception) {
                log.warn("session mirror failed for {}", due.id());
            }
        }
    }

    @EventListener
    public void onUnpair(DeviceChanged event) {
        if (!event.unpair() || event.stationId() == null) {
            return;
        }
        inTenant(event.tenantId(), () -> {
            SessionRow open = store.findOpen(event.stationId()).orElse(null);
            if (open == null) {
                return null;
            }
            if (store.complete(open.id(), now(), "UNPAIRED") > 0) {
                commands.expireOpen(event.tenantId(), event.stationId());
                stations.setCommandedState(event.stationId(), "LOCKED");
                publish(event.tenantId(), event.stationId());
                meters.counter("tivnox.session.transitions", "to", "UNPAIRED").increment();
            }
            return null;
        });
    }

    @EventListener
    public void onPaired(DeviceChanged event) {
        if (event.unpair() || event.stationId() == null) {
            return;
        }
        inTenant(event.tenantId(), () -> {
            stations.setCommandedState(event.stationId(), "RELEASED");
            publish(event.tenantId(), event.stationId());
            return null;
        });
    }

    public void revertRejectedRelease(UUID tenantId, UUID stationId) {
        inTenant(tenantId, () -> {
            if (store.findOpen(stationId).isEmpty()) {
                stations.setCommandedState(stationId, "LOCKED");
                publish(tenantId, stationId);
                log.info("release.rejected station={}", stationId);
            }
            return null;
        });
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private void applyRow(SessionRow row) {
        if (row.endedAt() != null) {
            return;
        }
        SessionState state = SessionState.valueOf(row.state());
        Instant now = now();
        SessionState next = machine.advance(state, now, row.startAt(), row.paidEndAt(), row.lockAt(),
                row.lockAt().plusSeconds(expiredDisplaySeconds));
        if (next == state) {
            return;
        }
        if (next == SessionState.LOCKED) {
            store.complete(row.id(), now, "COMPLETED");
            stations.setCommandedState(row.stationId(), "LOCKED");
        } else {
            store.updateState(row.id(), next.name());
        }
        publish(row.tenantId(), row.stationId());
        meters.counter("tivnox.session.transitions", "to", next.name()).increment();
        log.info("session.transition session={} from={} to={}", row.id(), state, next);
    }

    private UUID insertCommand(UUID tenantId, UUID stationId, UUID sessionId, UUID actorId, String type, String key,
            String payload, Instant expiresAt) {
        try {
            return commands.insert(tenantId, stationId, sessionId, actorId, type, key, payload, expiresAt);
        } catch (DataIntegrityViolationException exception) {
            if (constraint(exception, "commands_tenant_key")) {
                return commands.findByKey(key).orElseThrow().id();
            }
            throw exception;
        }
    }

    private static Outcome replay(CommandLog.StoredCommand existing, UUID stationId, String type) {
        if (!existing.stationId().equals(stationId) || !type.equals(existing.type())) {
            throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT", "That idempotency key was already used.");
        }
        return new Outcome(existing.id(), false);
    }

    private void publish(UUID tenantId, UUID stationId) {
        AfterCommit.run(() -> events.publishEvent(new SessionChanged(tenantId, stationId)));
    }

    private OpenSession toOpen(SessionRow row) {
        return new OpenSession(row.id(), row.state(), users.email(row.startedBy()), row.startAt(), row.paidEndAt(), row.lockAt(),
                row.paidSeconds(), row.graceSeconds(), row.extendedSeconds());
    }

    private Map<String, Object> historyItem(SessionRow row) {
        LinkedHashMap<String, Object> item = new LinkedHashMap<>();
        item.put("id", row.id());
        item.put("state", row.endedAt() == null ? row.state() : "LOCKED");
        item.put("started_by", users.email(row.startedBy()));
        item.put("start_at", row.startAt().toString());
        item.put("paid_end_at", row.paidEndAt().toString());
        item.put("lock_at", row.lockAt().toString());
        item.put("ended_at", row.endedAt() == null ? null : row.endedAt().toString());
        item.put("end_reason", row.endReason());
        item.put("paid_seconds", row.paidSeconds());
        item.put("grace_seconds", row.graceSeconds());
        item.put("extended_seconds", row.extendedSeconds());
        return item;
    }

    private <T> T inTenant(UUID tenantId, Work<T> work) {
        tenantContext.set(tenantId);
        try {
            return transactions.execute(status -> {
                TenantGuc.apply(jdbc, tenantId);
                return work.run();
            });
        } finally {
            tenantContext.clear();
        }
    }

    private String write(Map<String, Object> payload) {
        try {
            return json.writeValueAsString(payload);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static void checkKey(String key) {
        if (key == null || key.isBlank() || key.length() > 200) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IDEMPOTENCY_KEY", "Idempotency-Key is required.");
        }
    }

    private static UUID parseCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(cursor);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
        }
    }

    private static boolean constraint(DataIntegrityViolationException exception, String name) {
        String message = exception.getMostSpecificCause().getMessage();
        return message != null && message.contains(name);
    }

    public record OpenSession(
            UUID id,
            String state,
            String startedBy,
            Instant startAt,
            Instant paidEndAt,
            Instant lockAt,
            int paidSeconds,
            int graceSeconds,
            int extendedSeconds) {

        public Map<String, Object> asMap() {
            LinkedHashMap<String, Object> body = new LinkedHashMap<>();
            body.put("id", id);
            body.put("state", state);
            body.put("started_by", startedBy);
            body.put("start_at", startAt.toString());
            body.put("paid_end_at", paidEndAt.toString());
            body.put("lock_at", lockAt.toString());
            body.put("paid_seconds", paidSeconds);
            body.put("grace_seconds", graceSeconds);
            body.put("extended_seconds", extendedSeconds);
            return body;
        }
    }

    public record Snapshot(String state, Map<String, Object> session) {
    }

    private record Outcome(UUID commandId, boolean created) {
    }

    @FunctionalInterface
    private interface Work<T> {
        T run();
    }
}
