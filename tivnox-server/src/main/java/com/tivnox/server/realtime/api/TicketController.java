package com.tivnox.server.realtime.api;

import java.util.Map;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.tivnox.server.realtime.TicketService;

@RestController
@RequestMapping("/api/v1/realtime/tickets")
public class TicketController {

    private final TicketService tickets;

    public TicketController(TicketService tickets) {
        this.tickets = tickets;
    }

    @PostMapping
    Map<String, Object> issue(@AuthenticationPrincipal Jwt jwt) {
        String raw = tickets.issue(UUID.fromString(jwt.getClaimAsString("tid")), UUID.fromString(jwt.getSubject()));
        return Map.of("ticket", raw, "expires_in", 30);
    }
}
