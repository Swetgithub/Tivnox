# Handoff (2026-12-12)
- Branch: feature/phase-2. Phase 1 done and committed (4 tests pass, RLS verified on real PostgreSQL).
- Phase 2 (identity, audit, security) is WIP: 2 of 4 Phase2IdentityTest tests fail with DataIntegrityViolationException (PSQLException) at test lines 84 and 186. Root cause not found yet.
- Not started: Phases 3 to 8.
- Environment: Docker not installed, JDK 21 present, keep Gradle home on D: (GRADLE_USER_HOME=D:\gradle).
- Next: read the real DB error in tivnox-server/build/test-results/test/TEST-com.tivnox.server.Phase2IdentityTest.xml, fix the root cause (do not weaken constraints), then finish Phase 2 Definition of Done (spec Section 18).
- Source of truth: Tivnox_MASTER_SPEC.md (1038 lines). Read AGENTS.md and docs/spec-index.md first.

## Project status (2026-12-12)
Done: Phase 1 (foundation, RLS isolation, embedded PostgreSQL test provider, CI workflow). Phase 2 mostly (login, refresh rotation, staff, rate limit, password policy, audit, migrations V1 and V2). 2 of 4 Phase2IdentityTest tests fail.
Not started: Phase 3 (stations, 6-digit pairing, device WebSocket, presence). Phase 4 (session state machine, commands, simulator, contracts/ OpenAPI and JSON Schemas; contracts/ folder does not exist yet). Phase 5 Display app (blocked until Phase 0 TV results are in spec 13.9). Phase 6 Console. Phase 7 hardening. Phase 8 deploy and pilot.
Phase 0 (owner task): PoC app exists; results table in spec 13.9 still empty.
To check: no @Entity or repository classes seen in the file tree, verify how data access is done. Classes sit flat in module folders (spec wants api/domain/infra subfolders). main branch still has old NEXORA_MASTER_SPEC.md and nulif; clean up when merging feature/phase-2.
Rule: one phase per session to save tokens.
