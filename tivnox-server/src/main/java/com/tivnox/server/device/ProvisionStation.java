package com.tivnox.server.device;

import java.util.UUID;

public final class ProvisionStation {

    private final UUID tenantId;
    private final String name;
    private final UUID stationId;
    private UUID result;

    public ProvisionStation(UUID tenantId, String name, UUID stationId) {
        this.tenantId = tenantId;
        this.name = name;
        this.stationId = stationId;
    }

    public UUID tenantId() {
        return tenantId;
    }

    public String name() {
        return name;
    }

    public UUID stationId() {
        return stationId;
    }

    public void assigned(UUID result) {
        this.result = result;
    }

    public UUID result() {
        return result;
    }
}
