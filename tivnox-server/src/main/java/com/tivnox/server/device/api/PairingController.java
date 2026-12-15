package com.tivnox.server.device.api;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tivnox.server.device.DeviceService;
import com.tivnox.server.shared.ApiException;

import jakarta.servlet.http.HttpServletRequest;

@RestController
public class PairingController {

    private final DeviceService devices;

    public PairingController(DeviceService devices) {
        this.devices = devices;
    }

    @PostMapping("/api/v1/device/pairing/requests")
    Map<String, Object> create(@RequestBody CreatePairing body, HttpServletRequest request) {
        DeviceService.CreatedPairing created = devices.createRequest(
                body.installationId(), body.platform(), body.appVersion(), body.capabilities(), request.getRemoteAddr());
        return Map.of(
                "pairing_request_id", created.id(),
                "code", created.code(),
                "expires_at", created.expiresAt().toString(),
                "poll_secret", created.pollSecret());
    }

    @GetMapping("/api/v1/device/pairing/requests/{id}")
    Map<String, Object> poll(@PathVariable UUID id, @RequestHeader(value = "X-Poll-Secret", required = false) String secret) {
        DeviceService.PollResult result = devices.poll(id, secret);
        java.util.LinkedHashMap<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("status", result.status());
        body.put("expires_at", result.expiresAt().toString());
        if (result.deviceToken() != null) {
            body.put("device_token", result.deviceToken());
            body.put("device_id", result.deviceId());
            body.put("station_name", result.stationName());
        }
        return body;
    }

    @PostMapping("/api/v1/stations/pair")
    Map<String, Object> pair(@AuthenticationPrincipal Jwt jwt, @RequestBody PairBody body, HttpServletRequest request) {
        if (body.code() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAIRING_FAILED", "That code is not valid.");
        }
        DeviceService.Paired paired = devices.pair(
                UUID.fromString(jwt.getClaimAsString("tid")),
                UUID.fromString(jwt.getSubject()),
                body.code(),
                body.name(),
                body.stationId(),
                request.getRemoteAddr());
        return Map.of("station_id", paired.stationId(), "device_id", paired.deviceId());
    }

    public record CreatePairing(
            @JsonProperty("installation_id") UUID installationId,
            String platform,
            @JsonProperty("app_version") String appVersion,
            List<String> capabilities) {
    }

    public record PairBody(String code, String name, @JsonProperty("station_id") UUID stationId) {
    }
}
