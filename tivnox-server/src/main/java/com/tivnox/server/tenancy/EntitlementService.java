package com.tivnox.server.tenancy;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.tivnox.server.shared.ApiException;
import com.tivnox.server.shared.TenantContext;
import com.tivnox.server.shared.TenantGuc;

@Service
public class EntitlementService {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final TenantContext tenantContext;
    private final Clock clock;
    private final int graceDays;

    public EntitlementService(
            JdbcTemplate jdbc,
            TransactionTemplate transactions,
            TenantContext tenantContext,
            Clock clock,
            @Value("${tivnox.plan.grace-days:3}") int graceDays) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.clock = clock;
        this.graceDays = graceDays;
    }

    public int graceDays() {
        return graceDays;
    }

    public void requireActivePlan(UUID tenantId) {
        Plan plan = plan(tenantId);
        if (plan == null || !"ACTIVE".equals(plan.status())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "SUBSCRIPTION_INACTIVE", "This parlor plan is not active.");
        }
        if (plan.validUntil() != null && !clock.instant().isBefore(plan.validUntil().plus(graceDays, ChronoUnit.DAYS))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "SUBSCRIPTION_INACTIVE", "This parlor plan is not active.");
        }
    }

    public void requireStationSlot(UUID tenantId) {
        requireActivePlan(tenantId);
        Integer used = inTenant(tenantId, () -> jdbc.queryForObject(
                "select count(*) from stations where archived_at is null", Integer.class));
        Plan plan = plan(tenantId);
        if (plan != null && used != null && used >= plan.maxStations()) {
            throw new ApiException(HttpStatus.CONFLICT, "STATION_LIMIT", "This parlor has reached its station limit.");
        }
    }

    public Plan plan(UUID tenantId) {
        return inTenant(tenantId, () -> jdbc.query(
                "select status, max_stations, valid_until, name from tenants where id = ?",
                rs -> rs.next()
                        ? new Plan(
                                rs.getString(1),
                                rs.getInt(2),
                                rs.getTimestamp(3) == null ? null : rs.getTimestamp(3).toInstant(),
                                rs.getString(4))
                        : null,
                tenantId));
    }

    public boolean reminderDue(Plan plan) {
        if (plan == null || plan.validUntil() == null) {
            return false;
        }
        Instant now = clock.instant();
        return !now.isBefore(plan.validUntil().minus(2, ChronoUnit.DAYS));
    }

    private <T> T inTenant(UUID tenantId, java.util.function.Supplier<T> work) {
        UUID previous = tenantContext.current();
        tenantContext.set(tenantId);
        try {
            return transactions.execute(status -> {
                TenantGuc.apply(jdbc, tenantId);
                return work.get();
            });
        } finally {
            if (previous == null) {
                tenantContext.clear();
            } else {
                tenantContext.set(previous);
            }
        }
    }

    public record Plan(String status, int maxStations, Instant validUntil, String name) {
    }
}
