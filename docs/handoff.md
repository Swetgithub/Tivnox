# Handoff (2026-12-18, charter and spec amendments)

- Engineering charter is in `AGENTS.md`.
- Spec Section 22 records owner decisions of 2026-12-18 (FR-C17–FR-C24). Text only. Code is unchanged for those IDs.
- B1–B8 are in the tree. Server `gradlew test`: 38 passed, 0 failed. Console Vitest: 15 passed. Playwright: 1 passed.
- `TIVNOX_TIME_SCALE` default 1. Playwright and Phase 4 set 60. Banner when scale is not 1.
- Section 22 is not implemented. Real TVs are not verified. Do not push.

# Handoff (2026-12-12, after Phase 7)

- Directory: `D:\swet\swetdesktop\New folder (3)\Tivnox`. Branch: `feature/remaining`. Do not reset, clean, or push.
- Phase 6 Console and Phase 5 Display are committed. Phase 7 (this commit) is the no-TV hardening. Report: `docs/phase-7-report.md`.
- Server `gradlew test` after HSTS: 27 passed, 0 failed (includes `Phase7TotpTest` 2). Console Vitest 6 passed.
- Load: default pairing cap 20 refused the 21st device. With the cap raised to 80 for that process only, 80 devices connected and one start ack took 20 ms. Not 500. Machine was not saturated.
- `pg_dump` is not on PATH. Backup script was not run. No keystore. No deploy.
- Not verified: any tablet or TV. `docs/tv-compatibility.md` is all PENDING. Kiosk provisioning is unverified. Release APK is unsigned.
- Next: none of the requested phases remain as code work. Deployment needs your approval. Real TVs are not verified.
