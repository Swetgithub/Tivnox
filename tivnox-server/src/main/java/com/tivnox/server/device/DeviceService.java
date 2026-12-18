package com.tivnox.server.device;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tivnox.server.audit.AuditWriter;
import com.tivnox.server.device.domain.DeviceCapabilities;
import com.tivnox.server.device.infra.DeviceStore;
import com.tivnox.server.device.infra.DeviceStore.LockedPairing;
import com.tivnox.server.device.infra.DeviceStore.PollRow;
import com.tivnox.server.shared.AfterCommit;
import com.tivnox.server.shared.ApiException;
import com.tivnox.server.shared.TenantContext;
import com.tivnox.server.shared.TenantGuc;
import com.tivnox.server.shared.TokenHashes;
import com.tivnox.server.tenancy.EntitlementService;

@Service
public class DeviceService {

    private static final String INVALID_CODE = "That code is not valid.";

    private final DeviceStore store;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final TenantContext tenantContext;
    private final PairingRateLimiter limits;
    private final AuditWriter audit;
    private final ApplicationEventPublisher events;
    private final ObjectMapper json;
    private final Clock clock;
    private final long ttlSeconds;
    private final EntitlementService entitlements;
    private final SecureRandom random = new SecureRandom();

    public DeviceService(
            DeviceStore store,
            JdbcTemplate jdbc,
            TransactionTemplate transactions,
            TenantContext tenantContext,
            PairingRateLimiter limits,
            AuditWriter audit,
            ApplicationEventPublisher events,
            ObjectMapper json,
            Clock clock,
            @Value("${tivnox.pairing.ttl-seconds}") long ttlSeconds,
            EntitlementService entitlements) {
        this.store = store;
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.limits = limits;
        this.audit = audit;
        this.events = events;
        this.json = json;
        this.clock = clock;
        this.ttlSeconds = ttlSeconds;
        this.entitlements = entitlements;
    }

    public CreatedPairing createRequest(UUID installationId, String platform, String appVersion, List<String> capabilities, String ip) {
        List<String> checked = DeviceCapabilities.check(capabilities);
        if (installationId == null || blank(platform) || blank(appVersion) || platform.length() > 64 || appVersion.length() > 64) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
        }
        limits.beforeCreate(ip);
        String code = null;
        UUID id = UUID.randomUUID();
        String pollSecret = randomToken();
        Instant expires = clock.instant().plusSeconds(ttlSeconds);
        String capabilitiesJson = writeJson(checked);
        for (int attempt = 0; attempt < 8; attempt++) {
            code = String.format("%06d", random.nextInt(1_000_000));
            String candidate = code;
            try {
                transactions.executeWithoutResult(status -> store.insertPairing(
                        id, candidate, installationId, platform.trim(), appVersion.trim(), capabilitiesJson,
                        TokenHashes.sha256(pollSecret), expires));
                limits.created(ip);
                return new CreatedPairing(id, candidate, expires, pollSecret);
            } catch (DataAccessException exception) {
                if (!store.isUniqueViolation(exception)) {
                    throw exception;
                }
            }
        }
        throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many attempts.");
    }

    public PollResult poll(UUID pairingId, String pollSecret) {
        if (pairingId == null || pollSecret == null || pollSecret.isBlank()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "That pairing request does not exist.");
        }
        limits.beforePoll(pairingId);
        Optional<PollRow> row = store.poll(pairingId, TokenHashes.sha256(pollSecret));
        if (row.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "That pairing request does not exist.");
        }
        PollRow found = row.get();
        return new PollResult(found.status(), found.expiresAt(), found.deviceToken(), found.deviceId(), found.stationName());
    }

    public Paired pair(UUID tenantId, UUID actorId, String code, String name, UUID stationId, String ip) {
        if (code == null || !code.matches("\\d{6}")) {
            limits.beforeWrongCode(actorId, ip);
            limits.wrongCode(actorId, ip);
            if (code != null) {
                store.recordBadCode(code);
            }
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAIRING_FAILED", INVALID_CODE);
        }
        if (name == null || name.isBlank()) {
            if (stationId == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
            }
        } else if (stationId != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
        }
        limits.beforeWrongCode(actorId, ip);
        tenantContext.set(tenantId);
        try {
            Paired paired = transactions.execute(status -> {
                TenantGuc.apply(jdbc, tenantId);
                if (stationId == null) {
                    entitlements.requireStationSlot(tenantId);
                } else {
                    entitlements.requireActivePlan(tenantId);
                }
                Optional<LockedPairing> locked = store.lockPairing(code);
                if (locked.isEmpty()) {
                    limits.wrongCode(actorId, ip);
                    store.recordBadCode(code);
                    throw new ApiException(HttpStatus.BAD_REQUEST, "PAIRING_FAILED", INVALID_CODE);
                }
                if (stationId != null && store.activeForStation(stationId).isPresent()) {
                    throw new ApiException(HttpStatus.CONFLICT, "STATION_OCCUPIED", "That station already has a device.");
                }
                ProvisionStation provision = new ProvisionStation(tenantId, name, stationId);
                events.publishEvent(provision);
                if (provision.result() == null) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "PAIRING_FAILED", INVALID_CODE);
                }
                LockedPairing request = locked.get();
                UUID deviceId = UUID.randomUUID();
                String rawToken = randomToken();
                store.insertDevice(deviceId, tenantId, provision.result(), request.installationId(), request.platform(),
                        request.appVersion(), request.capabilitiesJson(), TokenHashes.sha256(rawToken));
                store.finishPairing(request.id(), tenantId, deviceId, provision.result(), rawToken);
                AfterCommit.run(() -> events.publishEvent(new DeviceChanged(tenantId, provision.result(), deviceId, false)));
                return new Paired(provision.result(), deviceId);
            });
            audit.record(tenantId, "USER", actorId, "PAIR", "station", paired.stationId(), ip);
            return paired;
        } finally {
            tenantContext.clear();
        }
    }

    public void unlink(UUID tenantId, UUID actorId, UUID stationId, String ip) {
        tenantContext.set(tenantId);
        try {
            UUID deviceId = transactions.execute(status -> {
                TenantGuc.apply(jdbc, tenantId);
                Optional<com.tivnox.server.device.infra.DeviceStore.ActiveDevice> active = store.activeForStation(stationId);
                if (active.isEmpty()) {
                    throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "That station does not exist.");
                }
                store.revoke(stationId);
                AfterCommit.run(() -> events.publishEvent(new DeviceChanged(tenantId, stationId, active.get().id(), true)));
                return active.get().id();
            });
            audit.record(tenantId, "USER", actorId, "UNLINK", "device", deviceId, ip);
        } finally {
            tenantContext.clear();
        }
    }

    public boolean hasActiveDevice(UUID tenantId, UUID stationId) {
        tenantContext.set(tenantId);
        try {
            return Boolean.TRUE.equals(transactions.execute(status -> {
                TenantGuc.apply(jdbc, tenantId);
                return store.activeForStation(stationId).isPresent();
            }));
        } finally {
            tenantContext.clear();
        }
    }

    public Optional<SeenDevice> activeDevice(UUID tenantId, UUID stationId) {
        tenantContext.set(tenantId);
        try {
            return transactions.execute(status -> {
                TenantGuc.apply(jdbc, tenantId);
                return store.activeForStation(stationId).map(DeviceService::seen);
            });
        } finally {
            tenantContext.clear();
        }
    }

    public Optional<AuthenticatedDevice> authenticate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        return store.findByTokenHash(TokenHashes.sha256(rawToken)).map(row -> new AuthenticatedDevice(
                row.id(), row.tenantId(), row.stationId(), row.revokedAt() != null, row.appVersion(), row.capabilitiesJson()));
    }

    public void noteSocket(String ip) {
        limits.beforeSocket(ip);
    }

    public void touch(UUID tenantId, UUID deviceId) {
        tenantContext.set(tenantId);
        try {
            transactions.executeWithoutResult(status -> {
                TenantGuc.apply(jdbc, tenantId);
                store.touch(deviceId, clock.instant());
            });
        } finally {
            tenantContext.clear();
        }
    }

    public void hello(UUID tenantId, UUID deviceId, String appVersion, List<String> capabilities) {
        List<String> checked = DeviceCapabilities.check(capabilities);
        tenantContext.set(tenantId);
        try {
            transactions.executeWithoutResult(status -> {
                TenantGuc.apply(jdbc, tenantId);
                store.replaceHello(deviceId, appVersion, writeJson(checked));
            });
        } finally {
            tenantContext.clear();
        }
    }

    public List<Stale> staleDevices(Instant cutoff) {
        return store.stale(cutoff).stream().map(row -> new Stale(row.deviceId(), row.tenantId(), row.stationId())).toList();
    }

    private static SeenDevice seen(com.tivnox.server.device.infra.DeviceStore.ActiveDevice device) {
        return new SeenDevice(device.id(), device.appVersion(), device.capabilitiesJson(), device.lastSeenAt(), device.healthJson());
    }

    public void recordLocalRelease(UUID tenantId, UUID deviceId, UUID stationId) {
        audit.record(tenantId, "DEVICE", deviceId, "LOCAL_RELEASE", "station", stationId, null,
                "{\"event\":\"local_release\"}");
    }

    public void recordHealth(UUID tenantId, UUID deviceId, String healthJson) {
        tenantContext.set(tenantId);
        try {
            transactions.executeWithoutResult(status -> {
                TenantGuc.apply(jdbc, tenantId);
                store.replaceHealth(deviceId, healthJson);
            });
        } finally {
            tenantContext.clear();
        }
    }

    public Instant now() {
        return clock.instant();
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String writeJson(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    public record CreatedPairing(UUID id, String code, Instant expiresAt, String pollSecret) {
    }

    public record PollResult(String status, Instant expiresAt, String deviceToken, UUID deviceId, String stationName) {
    }

    public record Paired(UUID stationId, UUID deviceId) {
    }

    public record SeenDevice(UUID id, String appVersion, String capabilitiesJson, Instant lastSeenAt, String healthJson) {
    }

    public record AuthenticatedDevice(UUID id, UUID tenantId, UUID stationId, boolean revoked, String appVersion, String capabilitiesJson) {
    }

    public record Stale(UUID deviceId, UUID tenantId, UUID stationId) {
    }
}
