package com.tivnox.server.realtime;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

@Component
public class DeviceSockets {

    private final ConcurrentHashMap<UUID, WebSocketSession> sessions = new ConcurrentHashMap<>();

    public void replace(UUID deviceId, WebSocketSession session) {
        WebSocketSession previous = sessions.put(deviceId, session);
        if (previous != null && previous != session && previous.isOpen()) {
            try {
                previous.close(CloseStatus.POLICY_VIOLATION);
            } catch (IOException ignored) {
                // The replacement session is the one that stays.
            }
        }
    }

    public void remove(UUID deviceId, WebSocketSession session) {
        sessions.remove(deviceId, session);
    }

    public void send(UUID deviceId, String json) {
        WebSocketSession session = sessions.get(deviceId);
        if (session == null || !session.isOpen()) {
            return;
        }
        try {
            synchronized (session) {
                session.sendMessage(new TextMessage(json));
                session.close(CloseStatus.NORMAL);
            }
        } catch (IOException ignored) {
            sessions.remove(deviceId, session);
        }
    }

    public boolean deliver(UUID deviceId, String json) {
        WebSocketSession session = sessions.get(deviceId);
        if (session == null || !session.isOpen() || json.length() > 16 * 1024) {
            return false;
        }
        try {
            synchronized (session) {
                if (!session.isOpen()) {
                    return false;
                }
                session.sendMessage(new TextMessage(json));
            }
            return true;
        } catch (IOException ignored) {
            sessions.remove(deviceId, session);
            return false;
        }
    }
}
