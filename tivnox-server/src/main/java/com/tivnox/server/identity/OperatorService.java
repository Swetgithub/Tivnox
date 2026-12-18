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
}
