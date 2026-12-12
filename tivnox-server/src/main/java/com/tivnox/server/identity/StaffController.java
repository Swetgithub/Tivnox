package com.tivnox.server.identity;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.tivnox.server.audit.AuditWriter;
import com.tivnox.server.shared.ApiException;
import com.tivnox.server.shared.TenantContext;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

@RestController
@RequestMapping("/api/v1/staff")
public class StaffController {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final TenantContext tenantContext;
    private final PasswordPolicy passwords;
    private final AuditWriter audit;

    public StaffController(JdbcTemplate jdbc, TransactionTemplate transactions, TenantContext tenantContext, PasswordPolicy passwords, AuditWriter audit) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.passwords = passwords;
        this.audit = audit;
    }

    @GetMapping
    Map<String, Object> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String cursor, @RequestParam(defaultValue = "50") int limit) {
        UUID tenantId = tenant(jwt);
        int size = Math.min(Math.max(limit, 1), 100);
        tenantContext.set(tenantId);
        try {
            List<Map<String, Object>> items = transactions.execute(status -> {
                jdbc.update("select set_config('app.tenant_id', ?, true)", tenantId.toString());
                return jdbc.queryForList(
                        """
                        select id, email, role, status from users
                        where role = 'STAFF' and (?::text is null or email > ?)
                        order by email
                        limit ?
                        """,
                        cursor, cursor, size);
            });
            String next = items.size() == size ? String.valueOf(items.get(items.size() - 1).get("email")) : null;
            return next == null ? Map.of("items", items) : Map.of("items", items, "next_cursor", next);
        } finally {
            tenantContext.clear();
        }
    }

    @PostMapping
    Map<String, Object> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateStaff body, HttpServletRequest request) {
        passwords.check(body.password());
        UUID tenantId = tenant(jwt);
        String email = body.email().trim().toLowerCase();
        String hash = passwords.encoder().encode(body.password());
        tenantContext.set(tenantId);
        UUID id;
        try {
            id = transactions.execute(status -> {
                jdbc.update("select set_config('app.tenant_id', ?, true)", tenantId.toString());
                Integer taken = jdbc.queryForObject("select count(*) from tivnox_lookup_user_by_email(?)", Integer.class, email);
                if (taken != null && taken > 0) {
                    throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "That email is already in use.");
                }
                return jdbc.queryForObject(
                        "insert into users (tenant_id, email, password_hash, role, status) values (?, ?, ?, 'STAFF', 'ACTIVE') returning id",
                        UUID.class, tenantId, email, hash);
            });
        } finally {
            tenantContext.clear();
        }
        audit.record(tenantId, "USER", UUID.fromString(jwt.getSubject()), "STAFF_CREATED", "user", id, request.getRemoteAddr());
        return Map.of("id", id, "email", email, "role", "STAFF", "status", "ACTIVE");
    }

    @PatchMapping("/{id}")
    Map<String, Object> patch(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody PatchStaff body, HttpServletRequest request) {
        UUID tenantId = tenant(jwt);
        if (body.password() != null) {
            passwords.check(body.password());
        }
        tenantContext.set(tenantId);
        try {
            Integer updated = transactions.execute(status -> {
                jdbc.update("select set_config('app.tenant_id', ?, true)", tenantId.toString());
                if (body.status() != null && !body.status().equals("ACTIVE") && !body.status().equals("DISABLED")) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "The request is invalid.");
                }
                String hash = body.password() == null ? null : passwords.encoder().encode(body.password());
                return jdbc.update(
                        """
                        update users set
                          status = coalesce(?, status),
                          password_hash = coalesce(?, password_hash)
                        where id = ? and role = 'STAFF'
                        """,
                        body.status(), hash, id);
            });
            if (updated == null || updated == 0) {
                throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Staff member was not found.");
            }
        } finally {
            tenantContext.clear();
        }
        audit.record(tenantId, "USER", UUID.fromString(jwt.getSubject()), "STAFF_UPDATED", "user", id, request.getRemoteAddr());
        return Map.of("id", id);
    }

    private static UUID tenant(Jwt jwt) {
        return UUID.fromString(jwt.getClaimAsString("tid"));
    }

    public record CreateStaff(@Email @NotBlank String email, @NotBlank String password) {
    }

    public record PatchStaff(String status, String password) {
    }
}
