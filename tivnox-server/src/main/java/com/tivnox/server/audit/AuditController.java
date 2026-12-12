package com.tivnox.server.audit;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.tivnox.server.shared.TenantContext;

@RestController
@RequestMapping("/api/v1/audit")
public class AuditController {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final TenantContext tenantContext;

    public AuditController(JdbcTemplate jdbc, TransactionTemplate transactions, TenantContext tenantContext) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
    }

    @GetMapping
    Map<String, Object> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "50") int limit) {
        UUID tenantId = UUID.fromString(jwt.getClaimAsString("tid"));
        int size = Math.min(Math.max(limit, 1), 100);
        tenantContext.set(tenantId);
        try {
            List<Map<String, Object>> items = transactions.execute(status -> {
                jdbc.update("select set_config('app.tenant_id', ?, true)", tenantId.toString());
                return jdbc.queryForList(
                        """
                        select id, actor_type, actor_id, action, target_type, target_id, created_at
                        from audit_log
                        order by created_at desc
                        limit ?
                        """,
                        size);
            });
            return Map.of("items", items == null ? List.of() : items);
        } finally {
            tenantContext.clear();
        }
    }
}
