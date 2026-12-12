package com.tivnox.server.realtime;

import java.time.Clock;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tivnox.server.command.CommandQueued;
import com.tivnox.server.command.CommandService;
import com.tivnox.server.device.DeviceService;
import com.tivnox.server.device.DeviceService.SeenDevice;

@Component
public class CommandDelivery {

    private final DeviceService devices;
    private final DeviceSockets sockets;
    private final CommandService commands;
    private final PresenceSweeper presence;
    private final ObjectMapper json;
    private final Clock clock;

    public CommandDelivery(DeviceService devices, DeviceSockets sockets, CommandService commands, PresenceSweeper presence,
            ObjectMapper json, Clock clock) {
        this.devices = devices;
        this.sockets = sockets;
        this.commands = commands;
        this.presence = presence;
        this.json = json;
        this.clock = clock;
    }

    @EventListener
    public void onQueued(CommandQueued event) {
        SeenDevice device = devices.activeDevice(event.tenantId(), event.stationId()).orElse(null);
        if (device != null) {
            try {
                ObjectNode envelope = json.createObjectNode();
                envelope.put("v", 1);
                envelope.put("type", "cmd");
                envelope.put("id", event.commandId().toString());
                envelope.put("ts", clock.instant().toString());
                envelope.set("payload", json.readTree(event.payloadJson()));
                if (sockets.deliver(device.id(), json.writeValueAsString(envelope))) {
                    commands.markSent(event.tenantId(), event.commandId());
                }
            } catch (Exception ignored) {
                // A malformed payload stays pending and is retried.
            }
        }
        presence.publishView(event.tenantId(), event.stationId());
    }
}
