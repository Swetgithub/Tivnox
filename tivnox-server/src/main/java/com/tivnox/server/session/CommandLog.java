package com.tivnox.server.session;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface CommandLog {

    Optional<StoredCommand> findByKey(String idempotencyKey);

    UUID insert(UUID tenantId, UUID stationId, UUID sessionId, UUID actorId, String type, String idempotencyKey,
            String payloadJson, Instant expiresAt);

    void expireOpen(UUID tenantId, UUID stationId);

    record StoredCommand(UUID id, UUID stationId, String type, UUID sessionId) {
    }
}
