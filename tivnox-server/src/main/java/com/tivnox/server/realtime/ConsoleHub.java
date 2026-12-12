package com.tivnox.server.realtime;

import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

@Component
public class ConsoleHub {

    private final ConcurrentHashMap<UUID, Set<WebSocketSession>> sessions = new ConcurrentHashMap<>();

    public void add(UUID tenantId, WebSocketSession session) {
        sessions.computeIfAbsent(tenantId, ignored -> ConcurrentHashMap.newKeySet()).add(session);
    }

    public void remove(UUID tenantId, WebSocketSession session) {
        Set<WebSocketSession> group = sessions.get(tenantId);
        if (group != null) {
            group.remove(session);
        }
    }

    public void publish(UUID tenantId, String json) {
        Set<WebSocketSession> group = sessions.get(tenantId);
        if (group == null) {
            return;
        }
        for (WebSocketSession session : group) {
            if (!session.isOpen()) {
                continue;
            }
            try {
                session.sendMessage(new TextMessage(json));
            } catch (IOException ignored) {
                remove(tenantId, session);
            }
        }
    }

    public int listeners(UUID tenantId) {
        Set<WebSocketSession> group = sessions.get(tenantId);
        return group == null ? 0 : group.size();
    }
}
