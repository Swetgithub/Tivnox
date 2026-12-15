package com.tivnox.server.station.api;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.tivnox.server.device.DeviceService;
import com.tivnox.server.station.StationService;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/v1/stations")
public class StationController {

    private final StationService stations;
    private final DeviceService devices;

    public StationController(StationService stations, DeviceService devices) {
        this.stations = stations;
        this.devices = devices;
    }

    @GetMapping
    Map<String, Object> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "50") int limit) {
        return stations.list(tenant(jwt), cursor, limit);
    }

    @GetMapping("/{id}")
    Map<String, Object> get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return stations.get(tenant(jwt), id);
    }

    @PatchMapping("/{id}")
    Map<String, Object> rename(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, String> body,
            HttpServletRequest request) {
        return stations.rename(tenant(jwt), actor(jwt), id, body.get("name"), request.getRemoteAddr());
    }

    @PostMapping("/{id}/unlink")
    ResponseEntity<Void> unlink(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, HttpServletRequest request) {
        devices.unlink(tenant(jwt), actor(jwt), id, request.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> archive(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, HttpServletRequest request) {
        stations.archive(tenant(jwt), actor(jwt), id, request.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    private static UUID tenant(Jwt jwt) {
        return UUID.fromString(jwt.getClaimAsString("tid"));
    }

    private static UUID actor(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
