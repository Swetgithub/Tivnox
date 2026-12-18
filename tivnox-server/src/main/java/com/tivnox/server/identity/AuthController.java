package com.tivnox.server.identity;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService auth;
    private final InviteResetService invites;

    public AuthController(AuthService auth, InviteResetService invites) {
        this.auth = auth;
        this.invites = invites;
    }

    @PostMapping("/forgot")
    ResponseEntity<Map<String, String>> forgot(@Valid @RequestBody ForgotRequest body, HttpServletRequest request) {
        invites.forgot(body.email(), request.getRemoteAddr());
        return ResponseEntity.ok(Map.of("detail", "If that email is registered, a reset link was sent."));
    }

    @PostMapping("/reset")
    ResponseEntity<Void> reset(@Valid @RequestBody TokenPasswordRequest body, HttpServletRequest request) {
        invites.resetPassword(body.token(), body.password(), request.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/invite")
    ResponseEntity<Void> invite(@Valid @RequestBody TokenPasswordRequest body, HttpServletRequest request) {
        invites.acceptInvite(body.token(), body.password(), request.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    @org.springframework.web.bind.annotation.PatchMapping("/profile")
    ResponseEntity<Void> profile(@AuthenticationPrincipal Jwt jwt, @RequestBody ProfileRequest body, HttpServletRequest request) {
        auth.updateProfile(
                UUID.fromString(jwt.getSubject()),
                UUID.fromString(jwt.getClaimAsString("tid")),
                body.displayName(),
                body.phone(),
                body.parlorName(),
                request.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/login")
    ResponseEntity<Map<String, Object>> login(@Valid @RequestBody LoginRequest body, HttpServletRequest request) {
        AuthService.Issued issued = auth.login(body.email(), body.password(), body.totp(), request.getRemoteAddr());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, issued.setCookie())
                .body(Map.of("access_token", issued.accessToken(), "token_type", "Bearer", "expires_in", 900));
    }

    @PostMapping("/refresh")
    ResponseEntity<Map<String, Object>> refresh(HttpServletRequest request) {
        AuthService.Issued issued = auth.refresh(readCookie(request), request, request.getRemoteAddr());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, issued.setCookie())
                .body(Map.of("access_token", issued.accessToken(), "token_type", "Bearer", "expires_in", 900));
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@AuthenticationPrincipal Jwt jwt, HttpServletRequest request) {
        auth.logout(readCookie(request), request, UUID.fromString(jwt.getSubject()), UUID.fromString(jwt.getClaimAsString("tid")), request.getRemoteAddr());
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, AuthService.cookie("", 0)).build();
    }

    @GetMapping("/me")
    AuthService.Me me(@AuthenticationPrincipal Jwt jwt) {
        return auth.me(UUID.fromString(jwt.getSubject()), UUID.fromString(jwt.getClaimAsString("tid")));
    }

    @PostMapping("/password")
    ResponseEntity<Void> password(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PasswordRequest body, HttpServletRequest request) {
        auth.changePassword(
                UUID.fromString(jwt.getSubject()),
                UUID.fromString(jwt.getClaimAsString("tid")),
                body.currentPassword(),
                body.newPassword(),
                request.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/2fa/setup")
    Map<String, String> setupTotp(@AuthenticationPrincipal Jwt jwt) {
        return auth.setupTotp(
                UUID.fromString(jwt.getSubject()),
                UUID.fromString(jwt.getClaimAsString("tid")),
                meEmail(jwt));
    }

    @PostMapping("/2fa/enable")
    Map<String, Object> enableTotp(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CodeRequest body, HttpServletRequest request) {
        return Map.of("recovery_codes", auth.enableTotp(
                UUID.fromString(jwt.getSubject()),
                UUID.fromString(jwt.getClaimAsString("tid")),
                body.code(),
                request.getRemoteAddr()));
    }

    @PostMapping("/2fa/disable")
    ResponseEntity<Void> disableTotp(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DisableTotpRequest body, HttpServletRequest request) {
        auth.disableTotp(
                UUID.fromString(jwt.getSubject()),
                UUID.fromString(jwt.getClaimAsString("tid")),
                body.password(),
                body.code(),
                request.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    private String meEmail(Jwt jwt) {
        return auth.me(UUID.fromString(jwt.getSubject()), UUID.fromString(jwt.getClaimAsString("tid"))).email();
    }

    private static String readCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (AuthService.REFRESH_COOKIE.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    public record LoginRequest(@Email @NotBlank String email, @NotBlank String password, String totp) {
    }

    public record PasswordRequest(@NotBlank String currentPassword, @NotBlank String newPassword) {
    }

    public record CodeRequest(@NotBlank String code) {
    }

    public record DisableTotpRequest(@NotBlank String password, @NotBlank String code) {
    }

    public record ForgotRequest(@Email @NotBlank String email) {
    }

    public record TokenPasswordRequest(@NotBlank String token, @NotBlank String password) {
    }

    public record ProfileRequest(String displayName, String phone, String parlorName) {
    }
}
