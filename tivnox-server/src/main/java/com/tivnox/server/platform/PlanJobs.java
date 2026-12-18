package com.tivnox.server.platform;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.github.kagkarlsson.scheduler.task.schedule.FixedDelay;
import com.tivnox.server.mail.EmailSender;
import com.tivnox.server.shared.TenantContext;
import com.tivnox.server.shared.TenantGuc;
import com.tivnox.server.tenancy.EntitlementService;

import org.springframework.transaction.support.TransactionTemplate;

@Configuration
public class PlanJobs {

    @Bean
    RecurringTask<Void> planSweep(
            PlanMaintenance maintenance,
            @Value("${tivnox.scheduler.poll-seconds}") int pollSeconds) {
        return Tasks.recurring("plan-sweep", FixedDelay.ofSeconds(Math.max(1, pollSeconds)))
                .execute((instance, context) -> maintenance.run());
    }

    @org.springframework.stereotype.Component
    public static class PlanMaintenance {

        private final JdbcTemplate jdbc;
        private final TransactionTemplate transactions;
        private final TenantContext tenantContext;
        private final EmailSender mail;
        private final Clock clock;
        private final EntitlementService entitlements;

        public PlanMaintenance(
                JdbcTemplate jdbc,
                TransactionTemplate transactions,
                TenantContext tenantContext,
                EmailSender mail,
                Clock clock,
                EntitlementService entitlements) {
            this.jdbc = jdbc;
            this.transactions = transactions;
            this.tenantContext = tenantContext;
            this.mail = mail;
            this.clock = clock;
            this.entitlements = entitlements;
        }

        public void run() {
            List<Reminder> due = jdbc.query(
                    "select tenant_id, name, owner_email, valid_until from tivnox_due_plan_reminders(?)",
                    (rs, row) -> new Reminder(
                            rs.getObject(1, UUID.class),
                            rs.getString(2),
                            rs.getString(3),
                            rs.getTimestamp(4).toInstant()),
                    Timestamp.from(clock.instant()));
            for (Reminder reminder : due) {
                mail.send(
                        reminder.email(),
                        "Tivnox plan reminder",
                        reminder.name() + " is valid until " + reminder.validUntil() + ".");
                tenantContext.set(reminder.tenantId());
                try {
                    transactions.executeWithoutResult(status -> {
                        TenantGuc.apply(jdbc, reminder.tenantId());
                        jdbc.update(
                                """
                                insert into plan_reminders (tenant_id, valid_until, sent_at)
                                values (?, ?, now())
                                on conflict (tenant_id) do update set valid_until = excluded.valid_until, sent_at = now()
                                """,
                                reminder.tenantId(), Timestamp.from(reminder.validUntil()));
                    });
                } finally {
                    tenantContext.clear();
                }
            }
            List<UUID> expired = jdbc.query(
                    "select tenant_id from tivnox_expired_plan_tenants(?, ?)",
                    (rs, row) -> rs.getObject(1, UUID.class),
                    Timestamp.from(clock.instant()),
                    entitlements.graceDays());
            for (UUID tenantId : expired) {
                tenantContext.set(tenantId);
                try {
                    transactions.executeWithoutResult(status -> {
                        TenantGuc.apply(jdbc, tenantId);
                        jdbc.update(
                                """
                                update stations
                                set commanded_state = 'LOCKED'
                                where archived_at is null
                                  and id not in (select station_id from sessions where ended_at is null)
                                """);
                    });
                } finally {
                    tenantContext.clear();
                }
            }
        }

        private record Reminder(UUID tenantId, String name, String email, java.time.Instant validUntil) {
        }
    }
}
