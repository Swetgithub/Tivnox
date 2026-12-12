package com.tivnox.server.session;

import java.util.UUID;

public record SessionChanged(UUID tenantId, UUID stationId) {
}
