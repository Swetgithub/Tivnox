package com.tivnox.server.shared;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;

public final class TenantGuc {

    private TenantGuc() {
    }

    public static void apply(JdbcTemplate jdbc, UUID tenantId) {
        jdbc.queryForObject("select set_config('app.tenant_id', ?, true)", String.class, tenantId.toString());
    }
}
