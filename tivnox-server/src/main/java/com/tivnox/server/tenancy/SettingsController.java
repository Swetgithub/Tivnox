package com.tivnox.server.tenancy;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tivnox.server.shared.ApiException;
import com.tivnox.server.shared.TenantContext;
import com.tivnox.server.shared.TenantGuc;

@RestController
@RequestMapping("/api/v1/settings")
public class SettingsController {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final TenantContext tenantContext;

    public SettingsController(JdbcTemplate jdbc, TransactionTemplate transactions, TenantContext tenantContext) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
    }

    @GetMapping
    Map<String, Object> get(@AuthenticationPrincipal Jwt jwt) {
        return read(tenantId(jwt));
    }

    @PatchMapping
    Map<String, Object> patch(@AuthenticationPrincipal Jwt jwt, @RequestBody PatchSettings body) {
        if (body.defaultGraceMinutes() != null
                && (body.defaultGraceMinutes() < 0 || body.defaultGraceMinutes() > 60)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
        }
        UUID tenantId = tenantId(jwt);
        tenantContext.set(tenantId);
        try {
            transactions.executeWithoutResult(status -> {
                TenantGuc.apply(jdbc, tenantId);
                jdbc.update(
                        """
                        update tenants set
                          final_warning_enabled = coalesce(?, final_warning_enabled),
                          default_grace_minutes = coalesce(?, default_grace_minutes)
                        where id = ?
                        """,
                        body.finalWarningEnabled(),
                        body.defaultGraceMinutes(),
                        tenantId);
            });
        } finally {
            tenantContext.clear();
        }
        return read(tenantId);
    }

    private Map<String, Object> read(UUID tenantId) {
        tenantContext.set(tenantId);
        try {
            return transactions.execute(status -> {
                TenantGuc.apply(jdbc, tenantId);
                return jdbc.queryForObject(
                        "select final_warning_enabled, default_grace_minutes from tenants where id = ?",
                        (rs, row) -> Map.of(
                                "final_warning_enabled", rs.getBoolean(1),
                                "default_grace_minutes", rs.getInt(2)),
                        tenantId);
            });
        } finally {
            tenantContext.clear();
        }
    }

    private static UUID tenantId(Jwt jwt) {
        return UUID.fromString(jwt.getClaimAsString("tid"));
    }

    public record PatchSettings(
            @JsonProperty("final_warning_enabled") Boolean finalWarningEnabled,
            @JsonProperty("default_grace_minutes") Integer defaultGraceMinutes) {
    }
}
