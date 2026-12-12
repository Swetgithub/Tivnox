package com.tivnox.server.tenancy;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class TenantSettings {

    private final JdbcTemplate jdbc;

    public TenantSettings(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean finalWarningEnabled(UUID tenantId) {
        Boolean enabled = jdbc.queryForObject(
                "select final_warning_enabled from tenants where id = ?",
                Boolean.class,
                tenantId);
        return !Boolean.FALSE.equals(enabled);
    }
}
