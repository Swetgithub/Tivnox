package com.tivnox.server.identity;

import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;

@Service
public class OperatorService {

    private final JdbcTemplate admin;
    private final PasswordPolicy passwords;

    public OperatorService(@Qualifier("flywayDataSource") DataSource adminDataSource, PasswordPolicy passwords) {
        this.admin = new JdbcTemplate(adminDataSource);
        this.passwords = passwords;
    }

    public UUID createTenantAndOwner(String tenantName, String email, String rawPassword) {
        passwords.check(rawPassword);
        String normalized = email.trim().toLowerCase();
        List<UUID> existing = admin.query(
                "select tenant_id from users where email = ?",
                (rs, row) -> rs.getObject(1, UUID.class),
                normalized);
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        String hash = passwords.encoder().encode(rawPassword);
        return admin.queryForObject(
                """
                with created as (
                    insert into tenants (name, status) values (?, 'ACTIVE') returning id
                )
                insert into users (tenant_id, email, password_hash, role, status)
                select id, ?, ?, 'OWNER', 'ACTIVE' from created
                returning tenant_id
                """,
                UUID.class,
                tenantName,
                normalized,
                hash);
    }

    public UUID createPlatformAdmin(String email, String rawPassword) {
        passwords.check(rawPassword);
        String normalized = email.trim().toLowerCase();
        List<UUID> existing = admin.query(
                "select id from users where email = ?",
                (rs, row) -> rs.getObject(1, UUID.class),
                normalized);
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        return admin.queryForObject(
                """
                insert into users (tenant_id, email, password_hash, role, status)
                values ('11111111-1111-4111-8111-111111111111', ?, ?, 'PLATFORM_ADMIN', 'ACTIVE')
                returning id
                """,
                UUID.class,
                normalized,
                passwords.encoder().encode(rawPassword));
    }

    public UUID ensurePlatformAdmin(String email, String rawPassword) {
        passwords.requireStartupPassword(rawPassword);
        String normalized = email.trim().toLowerCase();
        List<MapRow> existing = admin.query(
                "select id, role from users where email = ?",
                (rs, row) -> new MapRow(rs.getObject(1, UUID.class), rs.getString(2)),
                normalized);
        String hash = passwords.encoder().encode(rawPassword);
        if (!existing.isEmpty()) {
            MapRow row = existing.get(0);
            if (!"PLATFORM_ADMIN".equals(row.role())) {
                throw new IllegalStateException("TIVNOX_SUPERADMIN_EMAIL belongs to a non-platform account.");
            }
            admin.update(
                    "update users set password_hash = ?, status = 'ACTIVE', must_change_password = false where id = ?",
                    hash,
                    row.id());
            return row.id();
        }
        return admin.queryForObject(
                """
                insert into users (tenant_id, email, password_hash, role, status, must_change_password)
                values ('11111111-1111-4111-8111-111111111111', ?, ?, 'PLATFORM_ADMIN', 'ACTIVE', false)
                returning id
                """,
                UUID.class,
                normalized,
                hash);
    }

    public void resetPlatformAdminTotp(String email) {
        String normalized = email == null ? "" : email.trim().toLowerCase();
        List<UUID> ids = admin.query(
                "select id from users where email = ? and role = 'PLATFORM_ADMIN'",
                (rs, row) -> rs.getObject(1, UUID.class),
                normalized);
        if (ids.isEmpty()) {
            throw new IllegalStateException("No platform admin exists for that email.");
        }
        UUID id = ids.get(0);
        admin.update("update users set totp_secret_enc = null, totp_enabled = false where id = ?", id);
        admin.update("delete from recovery_codes where user_id = ?", id);
        admin.update("update refresh_tokens set revoked_at = coalesce(revoked_at, now()) where user_id = ?", id);
    }

    private record MapRow(UUID id, String role) {
    }
}
