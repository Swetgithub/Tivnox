# Handoff (2026-12-30, Display first launch)

- Directory: `D:\swet\swetdesktop\New folder (3)\Tivnox`. Branch: `feature/remaining`. Do not reset, clean, or push.
- The black first screen came from two source paths: the lock overlay covered Setup Check when overlay permission was already granted and the engine default was `LOCKED`, and the activity window and pairing layout were pure black with empty or dim text.
- `MainActivity` now draws immediately. `OverlayDecision` refuses the overlay unless the device is paired, permission is granted, and the state requires it. Diagnostics, crash save, and tag `TivnoxDisplay` are in the app.
- Engine tests: 33 passed, 0 failed, including `OverlayDecisionTest` 3. `assembleStagingDebug` succeeded. `lintStagingDebug`: 0 errors, 13 warnings. The staging debug APK contains the Section 13.6 permissions, both launcher categories, `specialUse`, and the subtype property.
- Server `gradlew test --rerun-tasks`: 49 passed, 0 failed. Console Vitest: 16 passed.
- Needs one run on the tablet. Follow `docs/tablet-test-checklist.md`. Real TVs are not verified. Do not push.

# Handoff (2026-12-26, Console rebuild)

- Directory: `D:\swet\swetdesktop\New folder (3)\Tivnox`. Branch: `feature/remaining`. Do not reset, clean, or push.
- Super admin is ensured from `TIVNOX_SUPERADMIN_EMAIL` and `TIVNOX_SUPERADMIN_PASSWORD` on every start. `reset-2fa --admin-email=...` clears a lost authenticator. Login is two steps. `/platform/admins` can create, edit, disable, and archive owners. A temporary password forces `/change-password`.
- Sign in with the email you set. The password is the value of `TIVNOX_SUPERADMIN_PASSWORD`, or the local seed in `DevSeed` when those variables are empty in `dev`. Docs do not repeat the password. If the server asks for a code, enter the authenticator code on the second step.
- `gradlew test`: 49 passed, 0 failed. Console Vitest: 16 passed. Playwright: 9 passed. Production JavaScript: 197.72 KB gzipped (193.94 KB before).
- Screenshots: `docs/ui/`. UX notes: `docs/ux-audit-2.md`. Effects: ADR 0014. Super admin: ADR 0013.
- Repeated Playwright runs can hit the login rate limit (5 failures in 10 minutes per IP). Wait for the window. Do not raise the limit.
- Docker is not installed. Images and compose were not run. Real TVs are not verified. No automated WCAG scanner.

# Handoff (2026-12-18, CI and migration-role audit)

- Directory: `D:\swet\swetdesktop\New folder (3)\Tivnox`. Branch: `feature/remaining`. Do not reset, clean, or push.
- Prod boot as `tivnox_owner` without `BYPASSRLS` failed Flyway V7: `PSQLException: new row violates row-level security policy for table "tenants"`. `init.sql` now creates that role with `BYPASSRLS`. A second prod boot applied V1–V7, `/actuator/health` returned `UP`, and a bad login returned `401 AUTH_FAILED`.
- Tests migrate as `tivnox_owner`. `gradlew test`: 43 passed, 0 failed. Display `:engine:test --rerun-tasks`: 30 passed. Staging debug APK and unsigned production APK assembled. Simulator `ws` is 8.23.3. `npm audit --audit-level=high`: simulator 0, Console exit 0 with 4 moderate findings only.
- `scripts/verify-pc.sh`: ALL OK. Server tests UP-TO-DATE after the 43-test run. Console Vitest 15 passed.
- `display.yml` installs `platform-tools`, `build-tools;36.0.0`, and `platforms;android-36`. `docker.yml` stops the stack only when `infra/.env` exists.
- Docker is not installed. Images, compose, Trivy, and the smoke test were not run here. GitHub logs for the failed tag were not readable without sign-in. Real TVs are not verified.

# Handoff (2026-12-18, CI permission and Spring patch)

- Directory: `D:\swet\swetdesktop\New folder (3)\Tivnox`. Branch: `feature/remaining`. Do not reset, clean, or push.
- `tivnox-server/gradlew`, `tivnox-display/gradlew`, and `scripts/*.sh` are mode 100755. `server.yml` also runs `chmod +x gradlew`.
- Spring Boot is 4.2.1. Resolved `spring-webmvc` is 7.1.1. JSON stays on Jackson 2 (ADR 0011). Spec section 5.1 still says Boot 3.x; 3.5.16 has no open-source Framework patch on Maven Central.
- `scripts/verify-pc.sh`: ALL OK. Server tests 42 passed, 0 failed. Console Vitest 15 passed.
- The image scan was not re-run here. Docker is not installed. Push and re-tag are for the founder. Real TVs are not verified.

# Handoff (2026-12-18, Docker files)

- Directory: `D:\swet\swetdesktop\New folder (3)\Tivnox`. Branch: `feature/remaining`. Do not reset, clean, or push.
- Dockerfiles, compose, env scripts, `docs/DOCKER.md`, and `.github/workflows/docker.yml` are written. Docker is not installed. No image was built and no container was run.
- `scripts/gen-env.ps1` was run once and refused a second write. `scripts/export-images.ps1` stopped because Docker is missing. hadolint is not installed.
- The compose stack, Trivy scan, smoke test, GHCR publish, and Display artifact upload stay unverified until CI runs.
- Real TVs are not verified. Do not push.

# Handoff (2026-12-18, Section 22 FR-C22–FR-C24)

- Directory: `D:\swet\swetdesktop\New folder (3)\Tivnox`. Branch: `feature/remaining`. Do not reset, clean, or push.
- Invite-only access, plan limits, persistent embedded PostgreSQL, and Console polish are in the tree. Setup for a new PC is `docs/SETUP.md`.
- Verified after the docs commit: `gradlew test --rerun-tasks` 42 passed, 0 failed. Console Vitest 15 passed, 0 failed. Earlier Playwright happy path, invite path, and screenshots passed. `bootJar` succeeded. The log tail showed a connection interrupt while the JVM was stopping; the test XML files have 0 failures.
- Dev seed (dev profile only) creates `admin@tivnox.local` and `owner@demo.tivnox.local`. The seed passwords stay in `DevSeed` and are not repeated here.
- Cross-tenant platform reads use SECURITY DEFINER functions (ADR 0009). `tivnox_app` has no BYPASSRLS.
- Real TVs are not verified. Do not push.

# Handoff (2026-12-18, Section 22 FR-C17–FR-C21)

- Directory: `D:\swet\swetdesktop\New folder (3)\Tivnox`. Branch: `feature/remaining`. Do not reset, clean, or push.
- RELEASED, RELEASE, universal Lock now, boot resume, Setup Check, local release, staging/production APKs, and `docs/tv-install.md` are in the tree. FR-C22–FR-C24 are not built.
- Server `gradlew test --rerun-tasks`: 41 passed, 0 failed. Display `:engine:test --rerun-tasks`: 30 passed. Console Vitest: 15 passed. Playwright happy path: 1 passed. `bootJar` succeeded.
- APKs: `tivnox-display-production-1.1.0.apk` and `tivnox-display-staging-1.1.0.apk` 527117 bytes, unsigned. `versionCode` 2, `versionName` 1.1.0. Banner 320×180. Label Tivnox. minSdk 28.
- After install the package stays stopped until the app is opened once. Real TVs are not verified. See `docs/tv-compatibility.md`.
- Next: FR-C22–FR-C24 when asked. Deployment needs approval. Do not push.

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
