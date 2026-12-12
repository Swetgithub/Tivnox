package com.tivnox.server.station;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.tivnox.server.device.ProvisionStation;

@Component
class StationProvisioning {

    private final StationService stations;

    StationProvisioning(StationService stations) {
        this.stations = stations;
    }

    @EventListener
    public void provision(ProvisionStation request) {
        if (request.stationId() != null) {
            request.assigned(stations.requireActive(request.tenantId(), request.stationId()));
        } else {
            request.assigned(stations.create(request.tenantId(), request.name()));
        }
    }
}
