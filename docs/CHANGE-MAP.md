# Change map

Verified against the code on `feature/remaining`.

Section 22 FR-C17–FR-C24 are in the code. Platform cross-tenant access is ADR 0009. Mail is ADR 0010. The server is Spring Boot 4.2.1 with `spring-webmvc` 7.1.1 (ADR 0011). The migration role `tivnox_owner` is `BYPASSRLS` so Flyway and the security-definer functions work under forced row security (ADR 0012).

| I want to change | Files | Tests | What can break |
|---|---|---|---|
| A station field on the wire | `StationService.view`, `contracts/openapi/tivnox-v1.yaml` `StationView`, `tivnox-console/src/lib/types.ts` | `gradlew test`, `npm test` in `tivnox-console` | Master grid, detail timers, live `station.updated` |
| A REST path or body | The controller, `contracts/openapi/tivnox-v1.yaml`, `tivnox-console/src/lib/api.ts` | Server test for that phase, Playwright if the screen uses it | Console calls and CSRF (`X-Tivnox-Request` on refresh and logout) |
| Validation errors or login rate limit | `ApiExceptionHandler`, `LoginRateLimiter`, Console forms | `Phase2IdentityTest`, pairing and password Vitest | Problem JSON may include `errors` and `retry_after`. Login still uses one generic message |
| A command type | `SessionService`, `CommandService`, device payload maps, simulator `Engine.apply` | `Phase4SessionTest`, `Phase22ReleasedTest`, `SessionStateMachineTest` | Ack, retry, console pending state. `RELEASE` rejected by an older TV returns the station to LOCKED |
| Last commanded idle state | `stations.commanded_state` (V6), `StationService.view`, `SessionService.snapshot` | `Phase3ChannelTest`, `Phase22ReleasedTest` | hello_ack `state` / `commanded_state`, Console Released chip |
| Device health | `devices.health_json` (V6), `DeviceSocketHandler` event branch, Console `StationDetail` | `Phase22ReleasedTest` | Setup Check failures on the station sheet |
| A protocol message | `contracts/device-protocol/v1/`, `DeviceSocketHandler`, `tivnox-simulator/simulator.ts`, `tivnox-display/engine` `Protocol.kt`, `DeviceConnection` | `ContractSchemaTest`, `ProtocolContractTest`, `Phase4SessionTest` | Pairing, hello, ack. Unknown fields are rejected |
| Default paid or grace time | `SessionLimits`, tenant `default_grace_minutes`, Console presets in `StationDetail.tsx` | `SessionStateMachineTest`, settings tests in `Phase2IdentityTest` | Start and extend ranges (1–720 paid, 0–60 grace) |
| Time compression | `TimeScale`, `TIVNOX_TIME_SCALE`, `application.yml` | `TimeScaleTest`, `TimeScaleDefaultTest` | Session length. Tests that need 1 min = 1 sec set `tivnox.session.time-scale=60` |
| A user-facing Console string | `tivnox-console/src/lib/strings.ts` only | `npm test` | Every screen. Do not hard-code a new sentence in a component |
| A role permission | `SecurityConfig` matchers, then the Console `me.role` checks | `Phase2IdentityTest` | Staff must not pair, rename, unlink, or open staff/audit/settings |
| A migration | New `V9__….sql` only. Do not edit V1–V8 | `gradlew test` on empty embedded Postgres | RLS policies and `SECURITY DEFINER` functions |
| Invite, reset, or plan limits | `InviteResetService`, `PlatformService`, `EntitlementService`, `V7` | `Phase22InviteTest` | Login, pairing, start, refresh revocation |
| Super admin from env, TOTP reset, owner admin page | `SuperAdminEnsure`, `OperatorService`, `PlatformAdminService`, `V8`, Console `AdminsPage` | `ConsoleAdminTest`, `SuperAdminEnsureTest`, Playwright `console-rebuild.spec.ts` | Login, forced password change, platform isolation |
| Console visual effects | `tivnox-console/src/components/fx/`, `src/styles/app.css` | Playwright reduced-motion case, `npm run build` gzip size | Bundle budget 200 KB gzipped. Reduced motion must stay instant |
| Dev data directory | `EmbeddedPostgresPostProcessor`, `TIVNOX_DATA_DIR` | Restart the dev server | A changed V7 checksum on an existing `.tivnox-data` directory |
| Spring Boot or a scanned library | `tivnox-server/gradle/libs.versions.toml`, `build.gradle.kts`, ADR 0011 | `gradlew test`, then the image scan in `docker.yml` | Boot 4 starter names, Jackson 2 compatibility properties, Testcontainers 2 imports |
| Docker images or the compose stack | `tivnox-server/Dockerfile`, `tivnox-console/Dockerfile`, `tivnox-console/nginx.conf`, `infra/docker-compose.yml`, `infra/postgres/init.sql` | `.github/workflows/docker.yml` builds, scans, and runs `scripts/smoke-test.sh`. Compose was not started on this PC. A local prod boot as `tivnox_owner` applied V1–V7 and answered `/actuator/health` | Refresh cookie and CSRF need the Console origin. `init.sql` runs only on an empty volume. An existing volume keeps the old role attributes until `ALTER ROLE tivnox_owner BYPASSRLS` |
| A Console screen | `tivnox-console/src/features/` and `src/app/router.tsx` | Vitest plus Playwright if the happy path changes | Live socket and the 401 refresh retry |
| Remaining or extra time on the station sheet | `tivnox-console/src/lib/sessionTiming.ts`, `StationDetail.tsx` | `session-timing.test.ts`, `SessionStateMachineTest` | Display must use `start_at`, `paid_end_at`, `lock_at` only |
| TV screen text | `tivnox-display/app/src/main/res/values/strings.xml`, `DisplayService.render` | `SessionEngineTest` does not cover strings. No device test | Locked, starting, grace, expired overlays |
| Whether the lock overlay may cover the screen | `OverlayDecision`, `DisplayService.render` | `OverlayDecisionTest` | An unpaired or RELEASED device must keep Setup Check or the pairing screen visible |
| Access token lifetime | `tivnox.jwt.access-minutes` (15) and Console `armRefresh` | `Phase2IdentityTest` | Console refresh timer is `expires_in - 60` seconds |
| Console 401 retry or pending command | `api.ts` refresh single-flight, `StationDetail.tsx` pending timeout and station refetch, `Shell.tsx` reconnect and `command.result` | `refresh-race.test.ts`, `pending.test.ts`, Playwright happy path | A stale `pending_command` keeps Release disabled; reuse of a rotated refresh token logs the owner out |
| Offline threshold | `tivnox.presence.offline-after-seconds` (75) and heartbeat 30s | `Phase3ChannelTest` | Station chip flips to Offline |
| Scheduler poll | `TIVNOX_SCHEDULER_POLL_SECONDS`, `SessionJobs`, `CommandJobs`, `db-scheduler.polling-interval` | `SchedulerPollTest`, `SessionEngineTest` | Server mirror delay. The TV timer uses absolute deadlines and does not wait for this poll |
| Refresh cookie | `AuthService.cookie` name `tivnox_refresh`, path `/api/v1/auth` | `Phase2IdentityTest`, `src/test/token.test.ts` | Login on `http://localhost:5173` only. CORS default is that origin |

## How to run

Server tests, from `tivnox-server`, `GRADLE_USER_HOME=D:\gradle` if the default Gradle home is small:

`.\gradlew.bat test`

Dev server with embedded PostgreSQL (no Docker):

`SPRING_PROFILES_ACTIVE=dev` and `TIVNOX_POSTGRES_EMBEDDED=true`, then `.\gradlew.bat bootRun` and operator args `--tivnox.operator.action=create-tenant --tenant-name=... --owner-email=... --owner-password=...`. Password length at least 12, not in `common-passwords.txt`.

Console, from `tivnox-console`:

`npm test` · `npm run dev` · `npm run e2e`

Set `npm_config_cache=D:\npm-cache` and `PLAYWRIGHT_BROWSERS_PATH=D:\playwright-browsers`.

Simulator, from `tivnox-simulator`, needs `TIVNOX_EMAIL`, `TIVNOX_PASSWORD`, and a running server, except `--scenario hold` which only prints `CODE` and waits:

`node --experimental-strip-types simulator.ts --scenario hold`

Display, from `tivnox-display`, `GRADLE_USER_HOME=D:\gradle`, `ANDROID_HOME` pointing at the installed SDK (`C:\Users\Admin\AppData\Local\Android\Sdk` on this machine):

`.\gradlew.bat :engine:test` · `.\gradlew.bat :app:assembleStagingDebug` · `.\gradlew.bat :app:assembleProductionRelease`

Release signing reads `TIVNOX_RELEASE_STORE`, `TIVNOX_RELEASE_STORE_PASSWORD`, `TIVNOX_RELEASE_KEY_ALIAS`, `TIVNOX_RELEASE_KEY_PASSWORD` from Gradle properties or the environment. Server URL is `TIVNOX_SERVER_URL`. Without signing values the release APK is unsigned. Do not commit a keystore. `local.properties` is local only. Install steps: `docs/tv-install.md`.

## Config

Server: `tivnox-server/src/main/resources/application.yml` plus `application-dev.yml`, `application-test.yml`, `application-prod.yml`.

Env: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `DB_MIGRATION_USER`, `DB_MIGRATION_PASSWORD`, `JWT_SIGNING_KEY` (at least 32 bytes), `JWT_KEY_ID`, `CORS_ALLOWED_ORIGINS` (exact origin, never `*`), `TIVNOX_POSTGRES_EMBEDDED` (`true` only for local dev), `TIVNOX_DATA_DIR`, `SPRING_PROFILES_ACTIVE`, `TIVNOX_PG_PROVIDER` (`testcontainers` in CI), `TOTP_ENCRYPTION_KEY` (at least 32 bytes; prod has no default), `TIVNOX_TIME_SCALE` (default 1), `TIVNOX_SCHEDULER_POLL_SECONDS` (default 5 prod, 1 dev and test), `TIVNOX_CONSOLE_URL`, `TIVNOX_EXPIRY_GRACE_DAYS`, `TIVNOX_SUPERADMIN_EMAIL`, `TIVNOX_SUPERADMIN_PASSWORD`, `TIVNOX_SUPERADMIN_REQUIRE_2FA`, `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD`, `SMTP_FROM`, `SMTP_STARTTLS`.

Time compression is `TIVNOX_TIME_SCALE` (property `tivnox.session.time-scale`, default 1). Scale 1 is real time: one Console minute lasts 60 seconds. Scale 60 makes one Console minute last 1 second. A Spring profile never turns compression on. When scale is not 1, `/api/v1/auth/me` returns `timeScale` and `secondsPerOwnerMinute`, and the Console shows a red banner `TEST MODE: 1 min = N sec`.

Console: `VITE_API_BASE` optional. Empty means same-origin `/api` through the Vite proxy to `127.0.0.1:8080`. The browser origin must be `http://localhost:5173` so the refresh cookie and CSRF origin check match. The container writes `TIVNOX_API_BASE` into `/config.js` at start. Leave it empty so the Console proxy keeps one origin. A hosted Console sets `VITE_API_BASE` to the server origin and that origin must be the CORS allowlist. Docker steps are `docs/DOCKER.md`. Pilot notes are `docs/runbook.md`. Workflows were not executed on this PC.
