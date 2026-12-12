package com.tivnox.server.station.domain;

import org.springframework.http.HttpStatus;

import com.tivnox.server.shared.ApiException;

public final class StationNames {

    private StationNames() {
    }

    public static String check(String name) {
        if (name == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
        }
        String trimmed = name.trim();
        if (trimmed.length() < 1 || trimmed.length() > 80 || trimmed.chars().anyMatch(ch -> ch < 0x20)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
        }
        return trimmed;
    }
}
