package com.tivnox.server.realtime.api;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tivnox.server.command.CommandService;
import com.tivnox.server.device.DeviceService;
import com.tivnox.server.device.DeviceService.AuthenticatedDevice;
import com.tivnox.server.realtime.DeviceSockets;
import com.tivnox.server.realtime.PresenceSweeper;
import com.tivnox.server.session.SessionService;
import com.tivnox.server.session.SessionService.Snapshot;
import com.tivnox.server.shared.ApiException;

@Component
public class DeviceSocketHandler extends TextWebSocketHandler implements HandshakeInterceptor {

    static final int MAX_FRAME = 16 * 1024;

    private final DeviceService devices;
    private final DeviceSockets sockets;
    private final PresenceSweeper presence;
    private final SessionService sessions;
    private final CommandService commands;
    private final ObjectMapper json;

    public DeviceSocketHandler(DeviceService devices, DeviceSockets sockets, PresenceSweeper presence, SessionService sessions,
            CommandService commands, ObjectMapper json) {
        this.devices = devices;
        this.sockets = sockets;
        this.presence = presence;
        this.sessions = sessions;
        this.commands = commands;
        this.json = json;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, org.springframework.web.socket.WebSocketHandler wsHandler,
            Map<String, Object> attributes) {
        String ip = "unknown";
        if (request instanceof ServletServerHttpRequest servlet) {
            ip = servlet.getServletRequest().getRemoteAddr();
        }
        try {
            devices.noteSocket(ip);
        } catch (ApiException exception) {
            if (response instanceof ServletServerHttpResponse servlet) {
                servlet.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
            }
            return false;
        }
        String header = request.getHeaders().getFirst("Authorization");
        String token = header != null && header.startsWith("Bearer ") ? header.substring(7).trim() : "";
        AuthenticatedDevice device = devices.authenticate(token).filter(found -> !found.revoked() && found.stationId() != null).orElse(null);
        if (device == null) {
            if (response instanceof ServletServerHttpResponse servlet) {
                servlet.setStatusCode(HttpStatus.UNAUTHORIZED);
            }
            return false;
        }
        attributes.put("deviceId", device.id());
        attributes.put("tenantId", device.tenantId());
        attributes.put("stationId", device.stationId());
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, org.springframework.web.socket.WebSocketHandler wsHandler, Exception exception) {
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sockets.replace(id(session, "deviceId"), session);
        devices.touch(id(session, "tenantId"), id(session, "deviceId"));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        if (message.getPayloadLength() > MAX_FRAME) {
            send(session, "error", Map.of("code", "FRAME_TOO_LARGE"));
            session.close(CloseStatus.TOO_BIG_TO_PROCESS);
            return;
        }
        JsonNode node;
        try {
            node = json.readTree(message.getPayload());
        } catch (IOException exception) {
            send(session, "error", Map.of("code", "PROTOCOL"));
            return;
        }
        if (node.path("v").asInt() != 1 || node.path("type").asText().isBlank()) {
            send(session, "error", Map.of("code", "PROTOCOL"));
            return;
        }
        String type = node.path("type").asText();
        UUID tenantId = id(session, "tenantId");
        UUID deviceId = id(session, "deviceId");
        UUID stationId = id(session, "stationId");
        devices.touch(tenantId, deviceId);
        if ("hello".equals(type)) {
            JsonNode payload = node.path("payload");
            String appVersion = payload.path("app_version").asText("");
            JsonNode caps = payload.path("capabilities");
            if (!caps.isArray() || appVersion.isBlank()) {
                send(session, "error", Map.of("code", "PROTOCOL"));
                return;
            }
            List<String> capabilities = new ArrayList<>();
            caps.forEach(item -> capabilities.add(item.asText()));
            try {
                devices.hello(tenantId, deviceId, appVersion, capabilities);
            } catch (ApiException exception) {
                send(session, "error", Map.of("code", "PROTOCOL"));
                return;
            }
            presence.markOnline(stationId);
            presence.publishView(tenantId, stationId);
            Snapshot snapshot = sessions.snapshot(tenantId, stationId);
            LinkedHashMap<String, Object> ack = new LinkedHashMap<>();
            ack.put("server_time", devices.now().toString());
            ack.put("heartbeat_interval_seconds", 30);
            ack.put("session", snapshot.session());
            ack.put("state", snapshot.state());
            ack.put("commanded_state", snapshot.state());
            send(session, "hello_ack", ack);
            String reported = payload.path("state").asText("");
            if (!reported.isBlank() && !reported.equals(snapshot.state())) {
                commands.issueSync(tenantId, stationId, snapshot.state(), snapshot.session());
            }
            if (!reported.isBlank()) {
                sessions.reportDeviceState(tenantId, stationId, reported);
            }
            commands.resendOpen(tenantId, stationId);
            return;
        }
        if ("ack".equals(type)) {
            String ref = node.path("payload").path("ref").asText("");
            String result = node.path("payload").path("result").asText("");
            UUID commandId;
            try {
                commandId = UUID.fromString(ref);
            } catch (IllegalArgumentException exception) {
                send(session, "error", Map.of("code", "PROTOCOL"));
                return;
            }
            if (!"APPLIED".equals(result) && !"REJECTED".equals(result)) {
                send(session, "error", Map.of("code", "PROTOCOL"));
                return;
            }
            String reason = node.path("payload").path("reason").asText("");
            commands.acknowledge(tenantId, commandId, result, reason);
            presence.markOnline(stationId);
            return;
        }
        if ("state".equals(type)) {
            String reported = node.path("payload").path("state").asText("");
            if (!reported.equals("LOCKED") && !reported.equals("RELEASED") && !reported.equals("STARTING")
                    && !reported.equals("RUNNING") && !reported.equals("GRACE") && !reported.equals("EXPIRED")) {
                send(session, "error", Map.of("code", "PROTOCOL"));
                return;
            }
            sessions.reportDeviceState(tenantId, stationId, reported);
            presence.markOnline(stationId);
            return;
        }
        if ("heartbeat".equals(type)) {
            presence.markOnline(stationId);
            return;
        }
        if ("event".equals(type)) {
            handleEvent(tenantId, deviceId, stationId, node.path("payload"));
            presence.markOnline(stationId);
            presence.publishView(tenantId, stationId);
            return;
        }
        send(session, "error", Map.of("code", "PROTOCOL"));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sockets.remove(id(session, "deviceId"), session);
    }

    private void handleEvent(UUID tenantId, UUID deviceId, UUID stationId, JsonNode payload) {
        String name = payload.path("name").asText("");
        if (name.isBlank() || name.length() > 64) {
            return;
        }
        if ("local_release".equals(name)) {
            devices.recordLocalRelease(tenantId, deviceId, stationId);
        }
        if ("setup_check".equals(name) || "permission_missing".equals(name) || "overlay_failed".equals(name)
                || "mute_failed".equals(name) || "boot_failed".equals(name)) {
            try {
                devices.recordHealth(tenantId, deviceId, json.writeValueAsString(payload));
            } catch (Exception exception) {
                devices.recordHealth(tenantId, deviceId, "{\"failed\":[\"" + name + "\"]}");
            }
        }
    }

    private void send(WebSocketSession session, String type, Object payload) throws IOException {
        session.sendMessage(new TextMessage(json.writeValueAsString(Map.of(
                "v", 1,
                "type", type,
                "id", UUID.randomUUID().toString(),
                "ts", devices.now().toString(),
                "payload", payload))));
    }

    private static UUID id(WebSocketSession session, String key) {
        return (UUID) session.getAttributes().get(key);
    }
}
