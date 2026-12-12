# Handoff (2026-12-12, after Console)

- Directory: `D:\swet\swetdesktop\New folder (3)\Tivnox`. Branch: `feature/remaining` (created from `feature/phase-2`). Do not reset, clean, or push.
- Phase 6 Console is in `tivnox-console/`. Report: `docs/phase-6-report.md`.
- Server baseline and the re-run after the embedded-Postgres hook: `gradlew test` 25 passed, 0 failed. Embedded PostgreSQL. No Docker.
- Playwright happy path: 1 passed (login, pair by code, start, extend, lock) against dev profile with `TIVNOX_POSTGRES_EMBEDDED=true` and `tivnox-simulator` `--scenario hold`.
- Vitest: 6 passed. `tsc --noEmit` and eslint exit 0. Main JS gzip about 181 KB.
- Data access stays JDBC. Do not edit V1–V4. Device tokens are not JWTs.
- Dev and test set `tivnox.session.seconds-per-minute` to 1.
- Not started: Display (Phase 5), Phase 7, Phase 8. 2FA routes are not implemented. Pairing-expiry job, refresh-token cleanup, and presence-on-db-scheduler are still open.
- Node on this machine is 22.14.0. TypeScript is pinned to 6.0.3 and jsdom to 27.4.0 because newer peers need a newer Node (ADR 0006).
- npm cache `D:\npm-cache`. Playwright browsers `D:\playwright-browsers`. `GRADLE_USER_HOME=D:\gradle`.
- Next: Phase 5 Display, `tivnox-display/`, package `com.tivnox.control`, classic Views, pure JVM module for `SessionEngine` and `ClockSync`. Do not install Android SDK components. Do not claim a real TV works.
