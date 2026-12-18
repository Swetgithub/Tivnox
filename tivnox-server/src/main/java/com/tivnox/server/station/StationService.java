package com.tivnox.server.station;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.tivnox.server.audit.AuditWriter;
import com.tivnox.server.command.CommandService;
import com.tivnox.server.command.CommandService.OpenCommand;
import com.tivnox.server.device.DeviceService;
import com.tivnox.server.device.DeviceService.SeenDevice;
import com.tivnox.server.session.SessionService;
import com.tivnox.server.session.SessionService.OpenSession;
import com.tivnox.server.session.StationViews;
import com.tivnox.server.shared.AfterCommit;
import com.tivnox.server.shared.ApiException;
import com.tivnox.server.shared.TenantContext;
import com.tivnox.server.shared.TenantGuc;
import com.tivnox.server.station.domain.StationNames;
import com.tivnox.server.station.infra.StationStore;
import com.tivnox.server.station.infra.StationStore.StationRow;

@Service
public class StationService implements StationViews {

    private final StationStore store;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final TenantContext tenantContext;
    private final DeviceService devices;
    private final SessionService sessions;
    private final CommandService commands;
    private final AuditWriter audit;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final long offlineAfterSeconds;

    public StationService(
            StationStore store,
            JdbcTemplate jdbc,
            TransactionTemplate transactions,
            TenantContext tenantContext,
            DeviceService devices,
            SessionService sessions,
            CommandService commands,
            AuditWriter audit,
            ApplicationEventPublisher events,
            Clock clock,
            @Value("${tivnox.presence.offline-after-seconds}") long offlineAfterSeconds) {
        this.store = store;
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.devices = devices;
        this.sessions = sessions;
        this.commands = commands;
        this.audit = audit;
        this.events = events;
        this.clock = clock;
        this.offlineAfterSeconds = offlineAfterSeconds;
    }

    public UUID create(UUID tenantId, String name) {
        String checked = StationNames.check(name);
        tenantContext.set(tenantId);
        try {
            return transactions.execute(status -> {
                TenantGuc.apply(jdbc, tenantId);
                try {
                    return store.insert(tenantId, checked);
                } catch (DataIntegrityViolationException exception) {
                    throw new ApiException(HttpStatus.CONFLICT, "NAME_TAKEN", "That station name is already used.");
                }
            });
        } finally {
            tenantContext.clear();
        }
    }

    public UUID requireActive(UUID tenantId, UUID stationId) {
        tenantContext.set(tenantId);
        try {
            return transactions.execute(status -> {
                TenantGuc.apply(jdbc, tenantId);
                StationRow row = store.find(stationId).filter(station -> !station.archived())
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "That station does not exist."));
                return row.id();
            });
        } finally {
            tenantContext.clear();
        }
    }

    public Map<String, Object> list(UUID tenantId, String cursor, int limit) {
        int size = Math.min(Math.max(limit, 1), 100);
        tenantContext.set(tenantId);
        try {
            List<Map<String, Object>> items = transactions.execute(status -> {
                TenantGuc.apply(jdbc, tenantId);
                return store.list(cursor, size).stream().map(row -> view(tenantId, row)).toList();
            });
            String next = items.size() == size ? String.valueOf(items.get(items.size() - 1).get("name")) : null;
            return next == null ? Map.of("items", items) : Map.of("items", items, "next_cursor", next);
        } finally {
            tenantContext.clear();
        }
    }

    public Map<String, Object> get(UUID tenantId, UUID stationId) {
        tenantContext.set(tenantId);
        try {
            return transactions.execute(status -> {
                TenantGuc.apply(jdbc, tenantId);
                StationRow row = store.find(stationId).filter(station -> !station.archived())
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "That station does not exist."));
                return view(tenantId, row);
            });
        } finally {
            tenantContext.clear();
        }
    }

    public Map<String, Object> rename(UUID tenantId, UUID actorId, UUID stationId, String name, String ip) {
        String checked = StationNames.check(name);
        tenantContext.set(tenantId);
        try {
            Map<String, Object> view = transactions.execute(status -> {
                TenantGuc.apply(jdbc, tenantId);
                try {
                    if (store.rename(stationId, checked) == 0) {
                        throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "That station does not exist.");
                    }
                } catch (DataIntegrityViolationException exception) {
                    throw new ApiException(HttpStatus.CONFLICT, "NAME_TAKEN", "That station name is already used.");
                }
                AfterCommit.run(() -> events.publishEvent(new StationChanged(tenantId, stationId)));
                return getWithin(stationId);
            });
            audit.record(tenantId, "USER", actorId, "RENAME", "station", stationId, ip);
            return view;
        } finally {
            tenantContext.clear();
        }
    }

    public void archive(UUID tenantId, UUID actorId, UUID stationId, String ip) {
        if (devices.hasActiveDevice(tenantId, stationId)) {
            throw new ApiException(HttpStatus.CONFLICT, "STATION_OCCUPIED", "Unlink the device before archiving the station.");
        }
        tenantContext.set(tenantId);
        try {
            transactions.executeWithoutResult(status -> {
                TenantGuc.apply(jdbc, tenantId);
                if (store.archive(stationId) == 0) {
                    throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "That station does not exist.");
                }
                AfterCommit.run(() -> events.publishEvent(new StationChanged(tenantId, stationId)));
            });
        } finally {
            tenantContext.clear();
        }
        audit.record(tenantId, "USER", actorId, "ARCHIVE", "station", stationId, ip);
    }

    public Map<String, Object> viewFor(UUID tenantId, UUID stationId) {
        return get(tenantId, stationId);
    }

    private Map<String, Object> getWithin(UUID stationId) {
        StationRow row = store.find(stationId).orElseThrow();
        return view(row.tenantId(), row);
    }

    private Map<String, Object> view(UUID tenantId, StationRow row) {
        SeenDevice device = devices.activeDevice(tenantId, row.id()).orElse(null);
        OpenSession open = sessions.openWithin(row.id()).orElse(null);
        OpenCommand pending = commands.openWithin(row.id()).orElse(null);
        Instant now = clock.instant();
        String viewState = "NO_DEVICE";
        boolean online = false;
        if (device != null) {
            online = device.lastSeenAt() != null && device.lastSeenAt().isAfter(now.minusSeconds(offlineAfterSeconds));
            if (!online) {
                viewState = "OFFLINE";
            } else if (open == null) {
                viewState = "RELEASED".equals(row.commandedState()) ? "RELEASED" : "LOCKED";
            } else {
                viewState = open.state();
            }
        }
        LinkedHashMap<String, Object> body = new LinkedHashMap<>();
        body.put("id", row.id());
        body.put("name", row.name());
        body.put("control_mode", row.controlMode());
        body.put("control_level", device != null && device.capabilitiesJson() != null && device.capabilitiesJson().contains("\"local_timer\"")
                ? "FULL" : "BASIC");
        body.put("view_state", viewState);
        if (device == null) {
            body.put("device", null);
        } else {
            LinkedHashMap<String, Object> deviceBody = new LinkedHashMap<>();
            deviceBody.put("online", online);
            deviceBody.put("last_seen_at", device.lastSeenAt() == null ? null : device.lastSeenAt().toString());
            deviceBody.put("app_version", device.appVersion());
            body.put("device", deviceBody);
        }
        body.put("device_health", parseHealth(device == null ? null : device.healthJson()));
        body.put("session", open == null ? null : open.asMap());
        if (pending == null) {
            body.put("pending_command", null);
        } else {
            LinkedHashMap<String, Object> command = new LinkedHashMap<>();
            command.put("id", pending.id());
            command.put("type", pending.type());
            command.put("status", pending.status());
            body.put("pending_command", command);
        }
        body.put("server_time", now.toString());
        return body;
    }

    private Map<String, Object> parseHealth(String healthJson) {
        LinkedHashMap<String, Object> health = new LinkedHashMap<>();
        health.put("failed", List.of());
        if (healthJson == null || healthJson.isBlank() || "{}".equals(healthJson)) {
            return health;
        }
        try {
            com.fasterxml.jackson.databind.JsonNode node = new com.fasterxml.jackson.databind.ObjectMapper().readTree(healthJson);
            if (node.path("failed").isArray()) {
                List<String> failed = new java.util.ArrayList<>();
                node.path("failed").forEach(item -> {
                    if (item.isTextual() && !item.asText().isBlank()) {
                        failed.add(item.asText());
                    }
                });
                health.put("failed", failed);
            }
        } catch (Exception ignored) {
            health.put("failed", List.of());
        }
        return health;
    }
}
