package com.tivnox.server.realtime;

import java.time.Clock;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tivnox.server.device.DeviceChanged;
import com.tivnox.server.device.DeviceService;
import com.tivnox.server.station.StationChanged;
import com.tivnox.server.station.StationService;

@Component
public class PresenceSweeper {

    private final DeviceService devices;
    private final StationService stations;
    private final ConsoleHub consoles;
    private final DeviceSockets sockets;
    private final ObjectMapper json;
    private final Clock clock;
    private final long offlineAfterSeconds;
    private final Set<UUID> announcedOnline = ConcurrentHashMap.newKeySet();

    public PresenceSweeper(
            DeviceService devices,
            StationService stations,
            ConsoleHub consoles,
            DeviceSockets sockets,
            ObjectMapper json,
            Clock clock,
            @Value("${tivnox.presence.offline-after-seconds}") long offlineAfterSeconds) {
        this.devices = devices;
        this.stations = stations;
        this.consoles = consoles;
        this.sockets = sockets;
        this.json = json;
        this.clock = clock;
        this.offlineAfterSeconds = offlineAfterSeconds;
    }

    public void markOnline(UUID stationId) {
        announcedOnline.add(stationId);
    }

    @Scheduled(fixedDelayString = "${tivnox.presence.sweep-ms:15000}")
    public void sweep() {
        devices.staleDevices(clock.instant().minusSeconds(offlineAfterSeconds)).forEach(stale -> {
            if (announcedOnline.remove(stale.stationId())) {
                publishView(stale.tenantId(), stale.stationId());
            }
        });
    }

    @EventListener
    public void onDevice(DeviceChanged event) {
        if (event.unpair()) {
            announcedOnline.remove(event.stationId());
            sockets.send(event.deviceId(), envelope("cmd", java.util.Map.of("cmd", "UNPAIR")));
        } else {
            announcedOnline.add(event.stationId());
        }
        publishView(event.tenantId(), event.stationId());
    }

    @EventListener
    public void onStation(StationChanged event) {
        publishView(event.tenantId(), event.stationId());
    }

    public void publishView(UUID tenantId, UUID stationId) {
        try {
            consoles.publish(tenantId, json.writeValueAsString(java.util.Map.of(
                    "v", 1,
                    "type", "station.updated",
                    "station", stations.viewFor(tenantId, stationId))));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        } catch (RuntimeException exception) {
            // Archived stations are no longer visible. Consoles refresh on reconnect.
        }
    }

    private String envelope(String type, Object payload) {
        try {
            return json.writeValueAsString(java.util.Map.of(
                    "v", 1,
                    "type", type,
                    "id", UUID.randomUUID().toString(),
                    "ts", clock.instant().toString(),
                    "payload", payload));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
