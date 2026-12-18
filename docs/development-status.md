# Development status

- Spec: `Tivnox_MASTER_SPEC.md` v1.0 plus Section 22 (2026-12-18), 1099 lines. FR-C17–FR-C24 are in the code.
- Sprint: server Phases 1–4 are done. Phase 6 Console, Phase 5 Display, and Phase 7 no-TV hardening are in the tree. Phase 8 files are written and not deployed. Phase 0 needs a physical TV.
- JDK: Temurin 21.0.12.1. Docker: not installed. Tests use embedded PostgreSQL (A-21).
- Phase 1: tests green locally (`gradlew test`, embedded PostgreSQL). CI workflow authored, not executed here.
- Phase 2 identity: `gradlew test` green locally. Includes login, refresh reuse, logout, password change, rate limit, staff authorization, tenant settings, and RLS.
- Phase 3: stations, pairing, device tokens, device WebSocket, presence, and tenant-scoped console events.
- Phase 4: session state machine, absolute deadlines, start/extend/lock, command log, ack, retry, expiry, db-scheduler, and the Section 14.1 simulator. `gradlew test` in `tivnox-server` on 2026-12-12: 25 tests passed, 0 failed.
- Phase 6 Console: `tivnox-console` on branch `feature/remaining`. Vitest 6 passed. Playwright happy path 1 passed (2026-12-12). Server `gradlew test` after the dev embedded-Postgres hook: 25 passed, 0 failed.
- Phase 5 Display: `tivnox-display`. Engine tests 16 passed (15 + 1) on 2026-12-12. Debug APK and unsigned minified release APK built. No device test. See `docs/phase-5-report.md` and `docs/tv-compatibility.md`.
- Phase 7: TOTP, HSTS-on-prod, security review, load of 80 simulator devices at 20 ms command ack, kiosk receiver (unverified), signing and backup docs. See `docs/phase-7-report.md`.
- 2026-12-18 bug pass: `gradlew test` 38 passed, 0 failed. Console Vitest 15 passed. Playwright happy path 1 passed. Time scale default 1. Scheduler poll default 5 prod / 1 dev and test.
- 2026-12-18 Section 22 FR-C17–FR-C21: `gradlew test --rerun-tasks` 41 passed, 0 failed. Engine tests 30 passed. Console Vitest 15 passed. Playwright 1 passed. Production APK `tivnox-display-production-1.1.0.apk` 527117 bytes, unsigned.
- 2026-12-18 Section 22 FR-C22–FR-C24, re-run after the docs commit: `gradlew test --rerun-tasks` 42 passed, 0 failed. Console Vitest 15 passed, 0 failed. Playwright was not started again. `bootJar` had already succeeded.
- 2026-12-18 Docker files written. Docker is not installed. Images, compose, Trivy, smoke test, and GHCR publish were not run. See `docs/DOCKER.md`.
- 2026-12-18 CI fix: executable bits on `gradlew` and `scripts/*.sh`. Spring Boot 4.2.1, `spring-webmvc` 7.1.1. `scripts/verify-pc.sh` ALL OK: server 42 passed, Console 15 passed. Image scan not re-run here.
- Next: deployment needs approval. Real TVs are not verified.
- Contradictions kept in view: §0.2 ranks Section 2 over Appendix A, but Appendix A says the appendix wins; §3 labels A-01 an open question while §20 decides it; Phase 3's definition of done requires a simulator that §14.1 places in Phase 4.
- Real-TV behaviour is not verified.
