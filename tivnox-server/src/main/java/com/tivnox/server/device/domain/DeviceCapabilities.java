package com.tivnox.server.device.domain;

import java.util.List;
import java.util.Set;

import com.tivnox.server.shared.ApiException;

import org.springframework.http.HttpStatus;

public final class DeviceCapabilities {

    public static final Set<String> KNOWN = Set.of("overlay", "mute", "power_off", "local_timer", "kiosk");

    private DeviceCapabilities() {
    }

    public static List<String> check(List<String> capabilities) {
        if (capabilities == null || capabilities.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
        }
        if (capabilities.stream().anyMatch(item -> item == null || !KNOWN.contains(item))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
        }
        return List.copyOf(capabilities);
    }

    public static String controlLevel(List<String> capabilities) {
        return capabilities != null && capabilities.contains("local_timer") ? "FULL" : "BASIC";
    }
}
