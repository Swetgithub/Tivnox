package com.tivnox.server.audit;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.tivnox.server.shared.TenantContext;

@Component
public class AuditWriter {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final TenantContext tenantContext;

    public AuditWriter(JdbcTemplate jdbc, TransactionTemplate transactions, TenantContext tenantContext) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
    }

    public void record(UUID tenantId, String actorType, UUID actorId, String action, String targetType, UUID targetId, String ip) {
        record(tenantId, actorType, actorId, action, targetType, targetId, ip, "{}");
    }

    public void record(UUID tenantId, String actorType, UUID actorId, String action, String targetType, UUID targetId, String ip,
            String metadataJson) {
        tenantContext.set(tenantId);
        try {
            transactions.executeWithoutResult(status -> jdbc.update(
                    """
                    insert into audit_log (tenant_id, actor_type, actor_id, action, target_type, target_id, ip, metadata)
                    values (?, ?, ?, ?, ?, ?, ?, cast(? as jsonb))
                    """,
                    tenantId, actorType, actorId, action, targetType, targetId, ip,
                    metadataJson == null || metadataJson.isBlank() ? "{}" : metadataJson));
        } finally {
            tenantContext.clear();
        }
    }
}
