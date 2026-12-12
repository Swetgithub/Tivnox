package com.tivnox.server.command;

import java.util.UUID;

public record CommandResolved(UUID tenantId, UUID stationId, UUID commandId, String result, String reason) {
}
