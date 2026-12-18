package com.tivnox.server.command;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tivnox.server.command.infra.CommandStore;
import com.tivnox.server.command.infra.CommandStore.Open;
import com.tivnox.server.session.SessionService;
import com.tivnox.server.shared.AfterCommit;
import com.tivnox.server.shared.TenantContext;
import com.tivnox.server.shared.TenantGuc;

import io.micrometer.core.instrument.MeterRegistry;

@Service
public class CommandService {

    private static final Logger log = LoggerFactory.getLogger(CommandService.class);

    private final CommandStore store;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final TenantContext tenantContext;
    private final ApplicationEventPublisher events;
    private final ObjectMapper json;
    private final Clock clock;
    private final MeterRegistry meters;
    private final SessionService sessions;
    private final long retryAfterSeconds;

    public CommandService(
            CommandStore store,
            JdbcTemplate jdbc,
            TransactionTemplate transactions,
            TenantContext tenantContext,
            ApplicationEventPublisher events,
            ObjectMapper json,
            Clock clock,
            MeterRegistry meters,
            SessionService sessions,
            @Value("${tivnox.session.retry-after-seconds}") long retryAfterSeconds) {
        this.store = store;
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.events = events;
        this.json = json;
        this.clock = clock;
        this.meters = meters;
        this.sessions = sessions;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public java.util.Optional<OpenCommand> openWithin(UUID stationId) {
        return store.latestOpen(stationId).map(row -> new OpenCommand(row.id(), row.type(), row.status()));
    }

    public void markSent(UUID tenantId, UUID commandId) {
        inTenant(tenantId, () -> {
            if (store.markSent(commandId, clock.instant()) > 0) {
                meters.counter("tivnox.commands", "event", "sent").increment();
            }
            return null;
        });
    }

    public void acknowledge(UUID tenantId, UUID commandId, String result, String reason) {
        if (!"APPLIED".equals(result) && !"REJECTED".equals(result)) {
            return;
        }
        String status = "APPLIED".equals(result) ? "ACKED" : "REJECTED";
        String trimmed = reason == null || reason.isBlank() ? null : reason.substring(0, Math.min(reason.length(), 200));
        inTenant(tenantId, () -> {
            if (store.acknowledge(commandId, status, clock.instant()) == 0) {
                return null;
            }
            meters.counter("tivnox.commands", "event", status.toLowerCase()).increment();
            UUID stationId = jdbc.query(
                    "select station_id from commands where id = ?",
                    rs -> rs.next() ? rs.getObject(1, UUID.class) : null,
                    commandId);
            String type = store.type(commandId).orElse("");
            if (stationId != null) {
                AfterCommit.run(() -> events.publishEvent(new CommandResolved(tenantId, stationId, commandId, result, trimmed)));
                if ("REJECTED".equals(result) && "RELEASE".equals(type)) {
                    AfterCommit.run(() -> sessions.revertRejectedRelease(tenantId, stationId));
                }
            }
            return null;
        });
    }

    public void resendOpen(UUID tenantId, UUID stationId) {
        for (Open row : inTenant(tenantId, () -> store.openForStation(stationId))) {
            events.publishEvent(new CommandQueued(row.tenantId(), row.stationId(), row.id(), row.payload()));
        }
    }

    public void issueSync(UUID tenantId, UUID stationId, String state, Object session) {
        String body;
        try {
            body = json.writeValueAsString(new SyncBody("SYNC", state, session));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
        inTenant(tenantId, () -> {
            UUID id = UUID.randomUUID();
            store.insert(id, tenantId, stationId, null, null, "SYNC", null, body, null);
            meters.counter("tivnox.commands", "event", "created").increment();
            AfterCommit.run(() -> events.publishEvent(new CommandQueued(tenantId, stationId, id, body)));
            return id;
        });
    }

    public void sweep() {
        Instant now = clock.instant();
        for (CommandStore.Expired row : store.expired(now)) {
            try {
                inTenant(row.tenantId(), () -> {
                    if (store.expire(row.id()) > 0) {
                        meters.counter("tivnox.commands", "event", "expired").increment();
                        AfterCommit.run(() -> events.publishEvent(
                                new CommandResolved(row.tenantId(), row.stationId(), row.id(), "EXPIRED", null)));
                        log.info("command.expired command={}", row.id());
                    }
                    return null;
                });
            } catch (RuntimeException exception) {
                log.warn("command expiry failed for {}", row.id());
            }
        }
        for (Open row : store.retry(now, now.minusSeconds(retryAfterSeconds))) {
            events.publishEvent(new CommandQueued(row.tenantId(), row.stationId(), row.id(), row.payload()));
        }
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

    public record OpenCommand(UUID id, String type, String status) {
    }

    public record SyncBody(String cmd, String state, Object session) {
    }

    @FunctionalInterface
    private interface Work<T> {
        T run();
    }
}
