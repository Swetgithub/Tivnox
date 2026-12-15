# ADR 0005 — Persisted session timers with db-scheduler

Section 11.3 names db-scheduler for session transitions, command expiry, and the other sweepers. Presence already uses `last_seen_at` plus a Spring schedule. Phase 4 adds db-scheduler for the jobs that must survive a process restart.

Choice: `com.github.kagkarlsson:db-scheduler-spring-boot-starter` 17.3.0 (Maven Central, 2026-11-30), the Spring Boot 3 starter. The `scheduled_tasks` table is created in Flyway from that release's PostgreSQL DDL. `tivnox_app` can read and write it. The table has no row-level security because it is scheduler metadata, not tenant data.

Session deadlines stay on `sessions`. A recurring `session-mirror` task calls `tivnox_due_sessions`, then applies `SessionStateMachine` once per due row under that row's tenant. Command expiry and retry use the same shape. The functions are `SECURITY DEFINER` and only return ids, the same narrow path as `tivnox_stale_devices` (ADR 0004). The migration role owns them. On this machine that role is the PostgreSQL superuser, which bypasses row-level security. A production migration role must keep that bypass, or these sweeps and the Phase 3 device lookup stop seeing rows under `FORCE ROW LEVEL SECURITY`.

The business clock remains the injected `Clock`. The scheduler decides when to wake up. The mirror compares stored deadlines with that clock, so running the task twice does not apply a transition twice.

`TODO(VERIFY):` db-scheduler 17.3.0 against the production PostgreSQL major once that instance exists. Local tests run on the embedded PostgreSQL 14.25 binaries.
