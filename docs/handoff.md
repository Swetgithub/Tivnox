# Handoff (2026-12-12, after Phase 7)

- Directory: `D:\swet\swetdesktop\New folder (3)\Tivnox`. Branch: `feature/remaining`. Do not reset, clean, or push.
- Phase 6 Console and Phase 5 Display are committed. Phase 7 (this commit) is the no-TV hardening. Report: `docs/phase-7-report.md`.
- Server `gradlew test` after HSTS: 27 passed, 0 failed (includes `Phase7TotpTest` 2). Console Vitest 6 passed.
- Load: default pairing cap 20 refused the 21st device. With the cap raised to 80 for that process only, 80 devices connected and one start ack took 20 ms. Not 500. Machine was not saturated.
- `pg_dump` is not on PATH. Backup script was not run. No keystore. No deploy.
- Not verified: any tablet or TV. `docs/tv-compatibility.md` is all PENDING. Kiosk provisioning is unverified. Release APK is unsigned.
- Next: Phase 8 files only. Check the Dockerfile. Add `.github/workflows/console.yml`, `display.yml`, `security.yml`. Write `infra/deploy` and `docs/runbook.md` for the free-tier pilot in spec 15.3 after checking current limits. Do not deploy, create accounts, or touch production.
