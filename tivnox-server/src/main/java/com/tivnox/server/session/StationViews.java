package com.tivnox.server.session;

import java.util.Map;
import java.util.UUID;

public interface StationViews {

    Map<String, Object> viewFor(UUID tenantId, UUID stationId);
}
