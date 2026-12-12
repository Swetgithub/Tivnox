package com.tivnox.server.identity;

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
                email.trim().toLowerCase(),
                hash);
    }
}
