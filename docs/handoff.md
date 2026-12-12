# Handoff (2026-12-12)

- Directory: `D:\swet\swetdesktop\New folder (3)\Tivnox`. Branch: `feature/phase-2`. Do not commit unless asked.
- Phase 1 and Phase 2 identity fixes remain in the working tree, including `TenantGuc` (`queryForObject` for `set_config`) and the access-token JWK `kid`.
- Phase 3 is implemented on top of that work: stations, six-digit pairing, hashed device tokens, device WebSocket, presence, and tenant-scoped console tickets.
- Latest `gradlew test` in `tivnox-server` must be re-read from the phase report after the verification run. Do not revive the old "two failing Phase 2 tests" note.
- Data access stays JDBC. Do not introduce JPA beside the RLS transaction hook.
- Device tokens are not JWTs. The resource server ignores `Authorization` on `/ws/**` and `/api/v1/device/pairing/**` so a device token is not parsed as a JWT.
- Mock MVC tests set `tivnox.realtime.websocket=false` because the mock servlet has no WebSocket container. The Phase 3 test and a normal server turn it on.
- Not started: Phase 4 sessions and commands, simulator scenario flags, Display, Console. Real TVs are not verified.
- Environment: Docker is not installed. JDK 21. `GRADLE_USER_HOME=D:\gradle`. Embedded PostgreSQL for tests.
- Next: Phase 4 session state machine, commands, and the Section 14.1 simulator scenarios.
- Source of truth: `Tivnox_MASTER_SPEC.md`. Read `AGENTS.md` and `docs/spec-index.md` first.

## Conflicts kept visible

- Section 5.1 names Spring Data JPA. The server uses JDBC so row-level security stays on one connection path.
- Section 11.3 names db-scheduler. Presence uses `last_seen_at` plus a Spring schedule. Persisted session timers in Phase 4 are the point to add db-scheduler, with an ADR.
- Section 14.1 puts the full simulator in Phase 4. Section 18 also asks Phase 3 to pair and stay online. That slice is `Phase3ChannelTest` plus `tivnox-simulator/pair-and-hold.mjs`. The Node script was not run here: there is no standalone PostgreSQL outside the test provider.
- Section 11.1 asks for `api/domain/infra` in every module. New station, device, and realtime code follows that. Identity and tenancy were not moved.
