package com.tivnox.server.station;

import java.util.UUID;

public record StationChanged(UUID tenantId, UUID stationId) {
}
