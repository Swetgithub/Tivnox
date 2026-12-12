# Handoff (2026-12-12)
- Branch: feature/phase-2. Phase 1 done and committed (4 tests pass, RLS verified on real PostgreSQL).
- Phase 2 (identity, audit, security) is WIP: 2 of 4 Phase2IdentityTest tests fail with DataIntegrityViolationException (PSQLException) at test lines 84 and 186. Root cause not found yet.
- Not started: Phases 3 to 8.
- Environment: Docker not installed, JDK 21 present, keep Gradle home on D: (GRADLE_USER_HOME=D:\gradle).
- Next: read the real DB error in tivnox-server/build/test-results/test/TEST-com.tivnox.server.Phase2IdentityTest.xml, fix the root cause (do not weaken constraints), then finish Phase 2 Definition of Done (spec Section 18).
- Source of truth: Tivnox_MASTER_SPEC.md (1038 lines). Read AGENTS.md and docs/spec-index.md first.
