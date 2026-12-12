# Development status

- Spec: `Tivnox_MASTER_SPEC.md` v1.0, 1038 lines, Sections 0–21 and Appendices A–E.
- Sprint: server Phases 1–4. Phases 0, 5, 6, 7, 8 are out of scope.
- JDK: Temurin 21.0.12.1. Docker: not installed. Tests use embedded PostgreSQL (A-21).
- Phase 1: tests green locally (`gradlew test`, embedded PostgreSQL). CI workflow authored, not executed here.
- Phase 2 identity: `gradlew test` green locally. Includes login, refresh reuse, logout, password change, rate limit, staff authorization, tenant settings, and RLS.
- Phase 3: stations, pairing, device tokens, device WebSocket, presence, and tenant-scoped console events.
- Phase 4: session state machine, absolute deadlines, start/extend/lock, command log, ack, retry, expiry, db-scheduler, and the Section 14.1 simulator. `gradlew test` in `tivnox-server` on 2026-12-12: 25 tests passed, 0 failed.
- Next: Phase 5 Display is outside this server sprint. Real TVs are not verified.
- Contradictions kept in view: §0.2 ranks Section 2 over Appendix A, but Appendix A says the appendix wins; §3 labels A-01 an open question while §20 decides it; Phase 3's definition of done requires a simulator that §14.1 places in Phase 4.
- Real-TV behaviour is not verified.
