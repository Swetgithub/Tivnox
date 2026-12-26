package com.tivnox.server.platform;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/api/v1/platform/admins")
public class PlatformAdminController {

    private final PlatformAdminService admins;
    private final PlatformController platform;

    public PlatformAdminController(PlatformAdminService admins, PlatformController platform) {
        this.admins = admins;
        this.platform = platform;
    }

    @GetMapping
    List<Map<String, Object>> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String q) {
        platform.requireTotp(jwt);
        return admins.list(q);
    }

    @PostMapping
    Map<String, Object> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateAdminRequest body, HttpServletRequest request) {
        platform.requireTotp(jwt);
        boolean mustChange = body.mustChangePassword() == null || body.mustChangePassword();
        return admins.create(
                UUID.fromString(jwt.getSubject()),
                body.email(),
                body.displayName(),
                body.parlorName(),
                body.phone(),
                body.maxStations(),
                body.validUntil(),
                body.password(),
                mustChange,
                request.getRemoteAddr());
    }

    @PatchMapping("/{id}")
    Map<String, Object> edit(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody AdminPatch body,
            HttpServletRequest request) {
        platform.requireTotp(jwt);
        admins.update(
                UUID.fromString(jwt.getSubject()),
                id,
                body.email(),
                body.displayName(),
                body.phone(),
                body.parlorName(),
                body.maxStations(),
                body.validUntil(),
                request.getRemoteAddr());
        return Map.of("id", id);
    }

    @PostMapping("/{id}/reset-password")
    Map<String, Object> resetPassword(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody ResetPasswordRequest body,
            HttpServletRequest request) {
        platform.requireTotp(jwt);
        boolean mustChange = body.mustChangePassword() == null || body.mustChangePassword();
        admins.resetPassword(UUID.fromString(jwt.getSubject()), id, body.password(), mustChange, request.getRemoteAddr());
        return Map.of("id", id);
    }

    @PostMapping("/{id}/disable")
    Map<String, Object> disable(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, HttpServletRequest request) {
        platform.requireTotp(jwt);
        admins.setOwnerStatus(UUID.fromString(jwt.getSubject()), id, "DISABLED", request.getRemoteAddr());
        return Map.of("status", "DISABLED");
    }

    @PostMapping("/{id}/enable")
    Map<String, Object> enable(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, HttpServletRequest request) {
        platform.requireTotp(jwt);
        admins.setOwnerStatus(UUID.fromString(jwt.getSubject()), id, "ACTIVE", request.getRemoteAddr());
        return Map.of("status", "ACTIVE");
    }

    @PostMapping("/{id}/resend")
    Map<String, Object> resend(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, HttpServletRequest request) {
        platform.requireTotp(jwt);
        return admins.resend(UUID.fromString(jwt.getSubject()), id, request.getRemoteAddr());
    }

    @PostMapping("/{id}/archive")
    Map<String, Object> archive(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, HttpServletRequest request) {
        platform.requireTotp(jwt);
        admins.archive(UUID.fromString(jwt.getSubject()), id, request.getRemoteAddr());
        return Map.of("status", "ARCHIVED");
    }

    public record CreateAdminRequest(
            @Email @NotBlank String email,
            String displayName,
            @NotBlank String parlorName,
            String phone,
            @NotNull Integer maxStations,
            @NotNull Instant validUntil,
            @NotBlank String password,
            Boolean mustChangePassword) {
    }

    public record AdminPatch(
            String email,
            String displayName,
            String phone,
            String parlorName,
            Integer maxStations,
            Instant validUntil) {
    }

    public record ResetPasswordRequest(@NotBlank String password, Boolean mustChangePassword) {
    }
}
