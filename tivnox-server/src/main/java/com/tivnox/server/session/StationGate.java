package com.tivnox.server.session;

import java.util.UUID;

public interface StationGate {

    void requireActive(UUID stationId);
}
