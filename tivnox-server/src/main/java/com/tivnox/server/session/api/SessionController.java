package com.tivnox.server.session.api;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tivnox.server.session.SessionService;
import com.tivnox.server.session.StationViews;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/v1/stations/{stationId}")
public class SessionController {

    private final SessionService sessions;
    private final StationViews stations;

    public SessionController(SessionService sessions, StationViews stations) {
        this.sessions = sessions;
        this.stations = stations;
    }

    @PostMapping("/sessions")
    ResponseEntity<Map<String, Object>> start(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID stationId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody StartSession body,
            HttpServletRequest request) {
        UUID commandId = sessions.start(tenant(jwt), actor(jwt), stationId, body.paidMinutes(), body.graceMinutes(),
                idempotencyKey, request.getRemoteAddr());
        return accepted(jwt, stationId, commandId);
    }

    @PostMapping("/sessions/current/extend")
    ResponseEntity<Map<String, Object>> extend(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID stationId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody ExtendSession body,
            HttpServletRequest request) {
        UUID commandId = sessions.extend(tenant(jwt), actor(jwt), stationId, body.addMinutes(), idempotencyKey,
                request.getRemoteAddr());
        return accepted(jwt, stationId, commandId);
    }

    @PostMapping("/release")
    ResponseEntity<Map<String, Object>> release(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID stationId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            HttpServletRequest request) {
        UUID commandId = sessions.release(tenant(jwt), actor(jwt), stationId, idempotencyKey, request.getRemoteAddr());
        return accepted(jwt, stationId, commandId);
    }

    @PostMapping("/lock")
    ResponseEntity<Map<String, Object>> lock(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID stationId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            HttpServletRequest request) {
        UUID commandId = sessions.lock(tenant(jwt), actor(jwt), stationId, idempotencyKey, request.getRemoteAddr());
        return accepted(jwt, stationId, commandId);
    }

    @GetMapping("/sessions")
    Map<String, Object> history(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID stationId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "50") int limit) {
        return sessions.history(tenant(jwt), stationId, cursor, limit);
    }

    private ResponseEntity<Map<String, Object>> accepted(Jwt jwt, UUID stationId, UUID commandId) {
        LinkedHashMap<String, Object> body = new LinkedHashMap<>();
        body.put("command_id", commandId);
        body.put("station", stations.viewFor(tenant(jwt), stationId));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(body);
    }

    private static UUID tenant(Jwt jwt) {
        return UUID.fromString(jwt.getClaimAsString("tid"));
    }

    private static UUID actor(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    public record StartSession(@JsonProperty("paid_minutes") int paidMinutes, @JsonProperty("grace_minutes") int graceMinutes) {
    }

    public record ExtendSession(@JsonProperty("add_minutes") int addMinutes) {
    }
}
