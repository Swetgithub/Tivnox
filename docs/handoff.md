# Handoff (2026-12-12)

- Directory: `D:\swet\swetdesktop\New folder (3)\Tivnox`. Branch: `feature/phase-2`. HEAD is still `5a50f11` plus uncommitted Phase 4 work. Do not commit unless asked. The `5a50f11` message says Phase 4, but that commit is the Phase 3 implementation.
- Phase 4 is implemented on that base: sessions, commands, db-scheduler, and `tivnox-simulator/simulator.ts`.
- Latest `gradlew test` in `tivnox-server`: 25 passed, 0 failed. Embedded PostgreSQL. Details are in `docs/phase-4-report.md`.
- Data access stays JDBC. Do not introduce JPA. Do not edit V1–V4 once they are applied; add a new migration.
- Device tokens are not JWTs. The resource server ignores `Authorization` on `/ws/**` and `/api/v1/device/pairing/**`.
- Staff may start, extend, lock, and read session history. Pair, rename, unlink, and archive stay owner-only.
- Dev and test set `tivnox.session.seconds-per-minute` to 1. Production stays 60.
- Not started: Display, Console, real-TV verification, pairing-expiry job, refresh-token cleanup, and moving presence off the Spring schedule.
- Environment: Docker is not installed. JDK 21. Node 22. `GRADLE_USER_HOME=D:\gradle`. Embedded PostgreSQL for tests.
- Next: Phase 5 Display, which is outside this server sprint.
- Source of truth: `Tivnox_MASTER_SPEC.md`. Read `AGENTS.md` and `docs/spec-index.md` first.

## Conflicts kept visible

- Section 5.1 names Spring Data JPA. The server uses JDBC so row-level security stays on one connection path.
- Section 11.3 names db-scheduler for several jobs. Session mirror and command sweep use it (ADR 0005). Presence still uses `last_seen_at` plus a Spring schedule.
- Section 14.1 asks for a TypeScript simulator. `simulator.ts` is executed with Node's type-stripping flag. `pair-and-hold.mjs` remains the smaller Phase 3 client and was still not run against a standalone server.
