package com.tivnox.server.platform;

import java.time.Instant;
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
public class PlatformAdminService {

    private final JdbcTemplate jdbc;
    private final PasswordPolicy passwords;
    private final InviteResetService invites;
    private final AuditWriter audit;
    private final PlatformService platform;

    public PlatformAdminService(
            JdbcTemplate jdbc,
            PasswordPolicy passwords,
            InviteResetService invites,
            AuditWriter audit,
            PlatformService platform) {
        this.jdbc = jdbc;
        this.passwords = passwords;
        this.invites = invites;
        this.audit = audit;
        this.platform = platform;
    }

    public List<Map<String, Object>> list(String search) {
        String needle = search == null ? "" : search.trim().toLowerCase();
        return jdbc.query("select * from tivnox_platform_list_admins()", (rs, row) -> {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("tenant_id", rs.getObject("tenant_id", UUID.class));
            body.put("user_id", rs.getObject("user_id", UUID.class));
            body.put("email", rs.getString("email"));
            body.put("display_name", rs.getString("display_name"));
            body.put("phone", rs.getString("phone"));
            body.put("parlor_name", rs.getString("parlor_name"));
            body.put("user_status", rs.getString("user_status"));
            body.put("tenant_status", rs.getString("tenant_status"));
            body.put("max_stations", rs.getInt("max_stations"));
            body.put("valid_until", instant(rs.getTimestamp("valid_until")));
            body.put("stations_used", rs.getInt("stations_used"));
            body.put("last_login_at", instant(rs.getTimestamp("last_login_at")));
            body.put("must_change_password", rs.getBoolean("must_change_password"));
            return body;
        }).stream().filter(row -> matches(row, needle)).toList();
    }

    public Map<String, Object> create(
            UUID actorId,
            String email,
            String displayName,
            String parlorName,
            String phone,
            int maxStations,
            Instant validUntil,
            String password,
            boolean mustChangePassword,
            String ip) {
        if (blank(email) || blank(parlorName) || maxStations < 1 || maxStations > 500 || validUntil == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
        }
        passwords.check(password);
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
        jdbc.query(
                "select tivnox_platform_create_owner(?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                rs -> null,
                tenantId,
                userId,
                parlorName.trim(),
                normalized,
                passwords.encoder().encode(password),
                blank(displayName) ? null : displayName.trim(),
                blank(phone) ? null : phone.trim(),
                maxStations,
                java.sql.Timestamp.from(validUntil),
                mustChangePassword);
        audit.record(tenantId, "USER", actorId, "OWNER_CREATED", "tenant", tenantId, ip);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tenant_id", tenantId);
        body.put("user_id", userId);
        body.put("owner_email", normalized);
        return body;
    }

    public void update(
            UUID actorId,
            UUID tenantId,
            String email,
            String displayName,
            String phone,
            String parlorName,
            Integer maxStations,
            Instant validUntil,
            String ip) {
        owner(tenantId);
        if (maxStations != null && (maxStations < 1 || maxStations > 500)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
        }
        if (email != null && !email.isBlank()) {
            String normalized = email.trim().toLowerCase();
            List<UUID> found = jdbc.query(
                    "select id from tivnox_lookup_user_by_email(?)",
                    (rs, row) -> rs.getObject(1, UUID.class),
                    normalized);
            Map<String, Object> current = owner(tenantId);
            if (!found.isEmpty() && !found.get(0).equals(current.get("id"))) {
                throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "That email is already used.");
            }
        }
        jdbc.queryForObject(
                "select tivnox_platform_update_admin(?, ?, ?, ?, ?, ?, ?)",
                Integer.class,
                tenantId,
                email,
                displayName,
                phone,
                parlorName,
                maxStations,
                validUntil == null ? null : java.sql.Timestamp.from(validUntil));
        audit.record(tenantId, "USER", actorId, "OWNER_UPDATED", "tenant", tenantId, ip);
    }

    public void resetPassword(UUID actorId, UUID tenantId, String password, boolean mustChange, String ip) {
        owner(tenantId);
        passwords.check(password);
        jdbc.queryForObject(
                "select tivnox_platform_reset_owner_password(?, ?, ?)",
                Integer.class,
                tenantId,
                passwords.encoder().encode(password),
                mustChange);
        audit.record(tenantId, "USER", actorId, "OWNER_PASSWORD_RESET", "tenant", tenantId, ip);
    }

    public void setOwnerStatus(UUID actorId, UUID tenantId, String status, String ip) {
        if (!"ACTIVE".equals(status) && !"DISABLED".equals(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
        }
        Map<String, Object> owner = owner(tenantId);
        if ("INVITED".equals(owner.get("status")) && "ACTIVE".equals(status)) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_INVITED", "That owner has not set a password yet.");
        }
        jdbc.queryForObject("select tivnox_platform_set_owner_status(?, ?)", Integer.class, tenantId, status);
        if ("ACTIVE".equals(status)) {
            jdbc.queryForObject("select tivnox_platform_set_status(?, ?)", Integer.class, tenantId, "ACTIVE");
        }
        audit.record(tenantId, "USER", actorId, "DISABLED".equals(status) ? "OWNER_DISABLED" : "OWNER_ENABLED",
                "tenant", tenantId, ip);
    }

    public Map<String, Object> resend(UUID actorId, UUID tenantId, String ip) {
        return platform.resend(actorId, tenantId, ip);
    }

    public void archive(UUID actorId, UUID tenantId, String ip) {
        owner(tenantId);
        jdbc.queryForObject("select tivnox_platform_archive_tenant(?)", Integer.class, tenantId);
        audit.record(tenantId, "USER", actorId, "TENANT_ARCHIVED", "tenant", tenantId, ip);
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

    private static boolean matches(Map<String, Object> row, String needle) {
        if (needle.isEmpty()) {
            return true;
        }
        return contains(row.get("email"), needle)
                || contains(row.get("display_name"), needle)
                || contains(row.get("parlor_name"), needle)
                || contains(row.get("phone"), needle);
    }

    private static boolean contains(Object value, String needle) {
        return value != null && value.toString().toLowerCase().contains(needle);
    }

    private static String instant(java.sql.Timestamp value) {
        return value == null ? null : value.toInstant().toString();
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
