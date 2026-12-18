package com.tivnox.server.platform;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.tivnox.server.audit.AuditWriter;
import com.tivnox.server.identity.InviteResetService;
import com.tivnox.server.identity.PasswordPolicy;
import com.tivnox.server.shared.ApiException;

@Service
public class PlatformService {

    private final JdbcTemplate jdbc;
    private final PasswordPolicy passwords;
    private final InviteResetService invites;
    private final AuditWriter audit;

    public PlatformService(JdbcTemplate jdbc, PasswordPolicy passwords, InviteResetService invites, AuditWriter audit) {
        this.jdbc = jdbc;
        this.passwords = passwords;
        this.invites = invites;
        this.audit = audit;
    }

    public List<Map<String, Object>> tenants() {
        return jdbc.query("select * from tivnox_platform_list_tenants()", (rs, row) -> {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("id", rs.getObject("id", UUID.class));
            body.put("name", rs.getString("name"));
            body.put("status", rs.getString("status"));
            body.put("max_stations", rs.getInt("max_stations"));
            body.put("valid_until", instant(rs.getTimestamp("valid_until")));
            body.put("owner_email", rs.getString("owner_email"));
            body.put("stations_used", rs.getInt("stations_used"));
            body.put("last_login_at", instant(rs.getTimestamp("last_login_at")));
            return body;
        });
    }

    public Map<String, Object> invite(UUID actorId, String email, String parlorName, int maxStations, Instant validUntil, String ip) {
        if (email == null || parlorName == null || parlorName.isBlank() || maxStations < 1 || maxStations > 500 || validUntil == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
        }
        String normalized = email.trim().toLowerCase();
        boolean exists = !jdbc.query(
                "select id from tivnox_lookup_user_by_email(?)",
                (rs, row) -> rs.getObject(1, UUID.class),
                normalized).isEmpty();
        if (exists) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "That email is already used.");
        }
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String unused = passwords.encoder().encode(UUID.randomUUID().toString() + "Aa1!");
        jdbc.query(
                "select tivnox_platform_invite(?, ?, ?, ?, ?, ?, ?)",
                rs -> null,
                tenantId, userId, parlorName.trim(), normalized, unused, maxStations, java.sql.Timestamp.from(validUntil));
        String link = invites.issueInvite(tenantId, userId, normalized);
        audit.record(tenantId, "USER", actorId, "OWNER_INVITED", "tenant", tenantId, ip);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tenant_id", tenantId);
        body.put("owner_email", normalized);
        body.put("invite_url", link);
        return body;
    }

    public Map<String, Object> resend(UUID actorId, UUID tenantId, String ip) {
        Map<String, Object> owner = owner(tenantId);
        if (!"INVITED".equals(owner.get("status"))) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_INVITED", "That owner has already set a password.");
        }
        String link = invites.issueInvite(tenantId, (UUID) owner.get("id"), (String) owner.get("email"));
        audit.record(tenantId, "USER", actorId, "OWNER_INVITE_RESENT", "tenant", tenantId, ip);
        return Map.of("invite_url", link);
    }

    public void setStatus(UUID actorId, UUID tenantId, String status, String ip) {
        if (!"ACTIVE".equals(status) && !"SUSPENDED".equals(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
        }
        owner(tenantId);
        jdbc.queryForObject("select tivnox_platform_set_status(?, ?)", Integer.class, tenantId, status);
        audit.record(tenantId, "USER", actorId, "SUSPENDED".equals(status) ? "TENANT_SUSPENDED" : "TENANT_REACTIVATED",
                "tenant", tenantId, ip);
    }

    public void editPlan(UUID actorId, UUID tenantId, Integer maxStations, Instant validUntil, String ip) {
        if (maxStations != null && (maxStations < 1 || maxStations > 500)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
        }
        owner(tenantId);
        jdbc.queryForObject(
                "select tivnox_platform_edit_plan(?, ?, ?)",
                Integer.class,
                tenantId, maxStations, validUntil == null ? null : java.sql.Timestamp.from(validUntil));
        audit.record(tenantId, "USER", actorId, "TENANT_PLAN_UPDATED", "tenant", tenantId, ip);
    }

    public Map<String, Object> addPayment(UUID actorId, UUID tenantId, int amountPaise, LocalDate paidOn, String mode,
            String reference, LocalDate periodStart, LocalDate periodEnd, String ip) {
        if (amountPaise < 0 || paidOn == null || blank(mode) || blank(reference) || periodStart == null || periodEnd == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
        }
        UUID id = UUID.randomUUID();
        jdbc.query(
                "select tivnox_platform_add_payment(?, ?, ?, ?, ?, ?, ?, ?, ?)",
                rs -> null,
                id, tenantId, amountPaise, paidOn, mode.trim(), reference.trim(), periodStart, periodEnd, actorId);
        audit.record(tenantId, "USER", actorId, "PAYMENT_RECORDED", "payment", id, ip);
        return Map.of("id", id);
    }

    public List<Map<String, Object>> payments(UUID tenantId) {
        return jdbc.query("select * from tivnox_platform_list_payments(?)", (rs, row) -> {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("id", rs.getObject("id", UUID.class));
            body.put("amount_paise", rs.getInt("amount_paise"));
            body.put("paid_on", rs.getDate("paid_on").toLocalDate().toString());
            body.put("mode", rs.getString("mode"));
            body.put("reference", rs.getString("reference"));
            body.put("period_start", rs.getDate("period_start").toLocalDate().toString());
            body.put("period_end", rs.getDate("period_end").toLocalDate().toString());
            return body;
        }, tenantId);
    }

    public List<Map<String, Object>> stations(UUID tenantId) {
        List<Map<String, Object>> items = new ArrayList<>();
        jdbc.query("select * from tivnox_platform_list_stations(?)", rs -> {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("id", rs.getObject("id", UUID.class));
            body.put("name", rs.getString("name"));
            body.put("archived", rs.getBoolean("archived"));
            items.add(body);
        }, tenantId);
        return items;
    }

    private Map<String, Object> owner(UUID tenantId) {
        List<Map<String, Object>> rows = jdbc.query(
                "select id, email, status from tivnox_platform_owner(?)",
                (rs, row) -> Map.of(
                        "id", rs.getObject(1, UUID.class),
                        "email", rs.getString(2),
                        "status", rs.getString(3)),
                tenantId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "That parlor was not found.");
        }
        return rows.get(0);
    }

    private static String instant(java.sql.Timestamp value) {
        return value == null ? null : value.toInstant().toString();
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
