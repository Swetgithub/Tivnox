# Phase 7 report

Date: 2026-12-12. Branch `feature/remaining`. No physical TV. No keystore was created.

## TOTP

ADR 0008. Library `dev.samstevens.totp:totp` 1.7.1. Secrets are AES-GCM in `users.totp_secret_enc`. Recovery codes are SHA-256 in `recovery_codes` (V5, not an edit of V1–V4). Owner routes: `POST /api/v1/auth/2fa/setup`, `/enable`, `/disable`. Login without a code returns `TOTP_REQUIRED` only after the password matches. Staff get 403. Console login shows a code field on that response. Account lets an owner enrol.

`gradlew test` after the HSTS change: BUILD SUCCESSFUL in 1m 39s. XML: Phase1 4, Contract 2, Phase2 6, Phase3 3, Phase4 5, Phase7 2, SessionStateMachine 5. 27 passed, 0 failed.

Console `npm test`: 4 files, 6 tests passed.

## Load

Default pairing create cap is 20 per window (`tivnox.pairing.create-max-per-window`). A first run with that default paired 20 devices and refused the 21st. A second run started the dev server with `--tivnox.pairing.create-max-per-window=80` and `--tivnox.device.ws-connect-max-per-minute=120` (not committed). Simulator `--scenario load` with `TIVNOX_LOAD_DEVICES=80`: RESULT devices 80, wanted 80, commandMs 20. Wall time about 2.7s. The machine was not saturated. 500 devices were not attempted.

## Other

HSTS is on only when `tivnox.security.require-tls` is true (prod). Dev and test leave it off.

`TivnoxDeviceAdmin` is in the manifest for `dpm set-device-owner`. Lock Task from the service still returns false. `docs/kiosk-provisioning.md` is unverified.

Release signing is documented in `docs/release-signing.md`. Unsigned release APK remains. No keystore.

`scripts/backup.ps1` and `docs/backup-restore.md` exist. `pg_dump` is not on PATH, so the script was not run.

`docs/security-review.md` lists SEC-01 through SEC-20.
