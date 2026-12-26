package com.tivnox.server.platform;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.tivnox.server.shared.ApiException;
import com.tivnox.server.shared.TenantContext;
import com.tivnox.server.shared.TenantGuc;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/api/v1/platform")
public class PlatformController {

    private final PlatformService platform;
    private final JdbcTemplate jdbc;
    private final TenantContext tenantContext;
    private final TransactionTemplate transactions;
    private final boolean require2fa;

    public PlatformController(
            PlatformService platform,
            JdbcTemplate jdbc,
            TenantContext tenantContext,
            TransactionTemplate transactions,
            @Value("${tivnox.superadmin.require-2fa:false}") boolean require2fa) {
        this.platform = platform;
        this.jdbc = jdbc;
        this.tenantContext = tenantContext;
        this.transactions = transactions;
        this.require2fa = require2fa;
    }

    @GetMapping("/tenants")
    List<Map<String, Object>> tenants(@AuthenticationPrincipal Jwt jwt) {
        requireTotp(jwt);
        return platform.tenants();
    }

    @PostMapping("/tenants")
    Map<String, Object> invite(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody InviteRequest body, HttpServletRequest request) {
        requireTotp(jwt);
        return platform.invite(
                UUID.fromString(jwt.getSubject()),
                body.email(),
                body.parlorName(),
                body.maxStations(),
                body.validUntil(),
                request.getRemoteAddr());
    }

    @PostMapping("/tenants/{id}/resend")
    Map<String, Object> resend(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, HttpServletRequest request) {
        requireTotp(jwt);
        return platform.resend(UUID.fromString(jwt.getSubject()), id, request.getRemoteAddr());
    }

    @PostMapping("/tenants/{id}/suspend")
    Map<String, Object> suspend(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, HttpServletRequest request) {
        requireTotp(jwt);
        platform.setStatus(UUID.fromString(jwt.getSubject()), id, "SUSPENDED", request.getRemoteAddr());
        return Map.of("status", "SUSPENDED");
    }

    @PostMapping("/tenants/{id}/reactivate")
    Map<String, Object> reactivate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, HttpServletRequest request) {
        requireTotp(jwt);
        platform.setStatus(UUID.fromString(jwt.getSubject()), id, "ACTIVE", request.getRemoteAddr());
        return Map.of("status", "ACTIVE");
    }

    @PatchMapping("/tenants/{id}")
    Map<String, Object> edit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody PlanPatch body, HttpServletRequest request) {
        requireTotp(jwt);
        platform.editPlan(UUID.fromString(jwt.getSubject()), id, body.maxStations(), body.validUntil(), request.getRemoteAddr());
        return Map.of("id", id);
    }

    @GetMapping("/tenants/{id}/stations")
    List<Map<String, Object>> stations(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        requireTotp(jwt);
        return platform.stations(id);
    }

    @GetMapping("/tenants/{id}/payments")
    List<Map<String, Object>> payments(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        requireTotp(jwt);
        return platform.payments(id);
    }

    @PostMapping("/tenants/{id}/payments")
    Map<String, Object> pay(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody PaymentRequest body,
            HttpServletRequest request) {
        requireTotp(jwt);
        return platform.addPayment(
                UUID.fromString(jwt.getSubject()),
                id,
                body.amountPaise(),
                body.paidOn(),
                body.mode(),
                body.reference(),
                body.periodStart(),
                body.periodEnd(),
                request.getRemoteAddr());
    }

    void requireTotp(Jwt jwt) {
        if (!require2fa) {
            return;
        }
        UUID tenantId = UUID.fromString(jwt.getClaimAsString("tid"));
        UUID userId = UUID.fromString(jwt.getSubject());
        tenantContext.set(tenantId);
        try {
            Boolean enabled = transactions.execute(status -> {
                TenantGuc.apply(jdbc, tenantId);
                return jdbc.queryForObject("select totp_enabled from users where id = ?", Boolean.class, userId);
            });
            if (!Boolean.TRUE.equals(enabled)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "TOTP_REQUIRED", "Two-factor authentication is required.");
            }
        } finally {
            tenantContext.clear();
        }
    }

    public record InviteRequest(
            @Email @NotBlank String email,
            @NotBlank String parlorName,
            @NotNull Integer maxStations,
            @NotNull Instant validUntil) {
    }

    public record PlanPatch(Integer maxStations, Instant validUntil) {
    }

    public record PaymentRequest(
            @NotNull Integer amountPaise,
            @NotNull LocalDate paidOn,
            @NotBlank String mode,
            @NotBlank String reference,
            @NotNull LocalDate periodStart,
            @NotNull LocalDate periodEnd) {
    }
}
