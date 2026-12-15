package com.tivnox.server.realtime.api;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import com.tivnox.server.realtime.ConsoleHub;
import com.tivnox.server.realtime.TicketService;

@Component
public class ConsoleSocketHandler extends TextWebSocketHandler implements HandshakeInterceptor {

    private final TicketService tickets;
    private final ConsoleHub hub;

    public ConsoleSocketHandler(TicketService tickets, ConsoleHub hub) {
        this.tickets = tickets;
        this.hub = hub;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, org.springframework.web.socket.WebSocketHandler wsHandler,
            Map<String, Object> attributes) {
        String ticket = null;
        if (request instanceof ServletServerHttpRequest servlet) {
            ticket = servlet.getServletRequest().getParameter("ticket");
        }
        TicketService.ConsolePrincipal principal = tickets.consume(ticket);
        if (principal == null) {
            if (response instanceof ServletServerHttpResponse servlet) {
                servlet.setStatusCode(HttpStatus.UNAUTHORIZED);
            }
            return false;
        }
        attributes.put("tenantId", principal.tenantId());
        attributes.put("userId", principal.userId());
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, org.springframework.web.socket.WebSocketHandler wsHandler, Exception exception) {
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        hub.add((UUID) session.getAttributes().get("tenantId"), session);
        session.sendMessage(new org.springframework.web.socket.TextMessage(
                "{\"v\":1,\"type\":\"server.hello\",\"payload\":{}}"));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        hub.remove((UUID) session.getAttributes().get("tenantId"), session);
    }
}
