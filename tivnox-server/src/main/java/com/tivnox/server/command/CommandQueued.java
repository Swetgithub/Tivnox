package com.tivnox.server.command;

import java.util.UUID;

public record CommandQueued(UUID tenantId, UUID stationId, UUID commandId, String payloadJson) {
}
