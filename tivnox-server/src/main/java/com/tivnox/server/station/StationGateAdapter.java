package com.tivnox.server.station;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.tivnox.server.session.StationGate;
import com.tivnox.server.shared.ApiException;
import com.tivnox.server.station.infra.StationStore;

@Component
public class StationGateAdapter implements StationGate {

    private final StationStore store;

    public StationGateAdapter(StationStore store) {
        this.store = store;
    }

    @Override
    public void requireActive(UUID stationId) {
        StationStore.StationRow row = store.find(stationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "That station does not exist."));
        if (row.archived()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "That station does not exist.");
        }
    }

    @Override
    public String commandedState(UUID stationId) {
        requireActive(stationId);
        String state = store.commandedState(stationId);
        return "RELEASED".equals(state) ? "RELEASED" : "LOCKED";
    }

    @Override
    public void setCommandedState(UUID stationId, String state) {
        requireActive(stationId);
        if (!"LOCKED".equals(state) && !"RELEASED".equals(state)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
        }
        store.setCommandedState(stationId, state);
    }
}
