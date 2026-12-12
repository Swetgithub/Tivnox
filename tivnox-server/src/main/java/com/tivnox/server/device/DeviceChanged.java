package com.tivnox.server.device;

import java.util.UUID;

public record DeviceChanged(UUID tenantId, UUID stationId, UUID deviceId, boolean unpair) {
}
