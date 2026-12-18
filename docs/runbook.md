# Pilot runbook

Files only. Nothing here was deployed. No account was created. Limits were read on 2026-12-12 from the vendor pages named in `infra/deploy/README.md`. Re-read them before you rely on a number.

## What the free tier will do

The TV lock still fires from deadlines on the device if the server sleeps. The Console and a new pairing will wait. On Render's free web service that wait is about a minute after 15 minutes of no HTTP and no WebSocket message. A keep-alive ping every 10 minutes would consume almost the whole 750 hour allowance for one service (24 × 31 = 744). Do not add a second free service in the same workspace if you ping this one all month.

Neon free compute sleeps after 5 minutes and also stops for the month if the project uses 100 CU-hours or 5 GB of public transfer. Storage cap is 1 GB per project. The first query after sleep is a short resume, not a restore.

Cloudflare Pages is for `tivnox-console` `dist/` only. The server WebSocket stays on the container host.

## Before you ask for approval to deploy

1. Create the Neon project and the Render service yourself. Put the URLs in the host env, not in git.
2. Fill `infra/deploy/pilot.env.example` on the host. `JWT_SIGNING_KEY` and `TOTP_ENCRYPTION_KEY` are at least 32 bytes. `CORS_ALLOWED_ORIGINS` is the exact Pages origin, never `*`.
3. A machine with Docker can run the whole stack from `docs/DOCKER.md`. The server image context is still `tivnox-server/`. The Console image context is `tivnox-console/`. Neither image was built on this PC.
4. The server image runs as user `tivnox` (uid 10001) with the prod profile. Health check is `GET http://127.0.0.1:8080/actuator/health`. The default compose stack sets `TIVNOX_SECURITY_REQUIRE_TLS=false` because that health check is HTTP. Leave TLS termination at the proxy. The images are not published from this machine. Base image digests are not pinned.
5. Run the operator once, from a shell that has the migration credentials: `--tivnox.operator.action=create-tenant` with a password of at least 12 characters that is not in `common-passwords.txt`.
6. Upload the Console `dist/` to Pages. Set `VITE_API_BASE` at build time to the server origin if the Console is not on the same host. The browser origin must be listed in `CORS_ALLOWED_ORIGINS`.
7. Sideload the APK. Signing is `docs/release-signing.md`. Do not use the free host for Play Store.
8. Backups: Neon free instant restore is 6 hours. `scripts/backup.ps1` needs `pg_dump`, which was not on this machine. A paid customer needs a tested restore (SEC-18). This pilot is not that.

## CI

`.github/workflows/server.yml` already runs server tests with Testcontainers. `console.yml`, `display.yml`, and `security.yml` are added and were not executed here. Console Playwright stays local because `playwright.config.ts` calls `gradlew.bat`.

## Stop

Do not point a real parlor at this until you approve it. A sleeping server is acceptable only while the TV keeps its own deadlines, and only after you have read the current vendor limits again.
