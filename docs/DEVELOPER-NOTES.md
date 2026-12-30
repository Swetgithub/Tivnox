# Developer notes

Verified by reading the code on `feature/remaining` unless a line says unverified.

Section 22 (2026-12-18) is the current product rule where it conflicts with FR-C01. RELEASED, invite-only access, and plan expiry are in this tree.

## Server

Spring Boot 4.2.1, Framework 7.1.1, Java 21. JSON uses Jackson 2 via `spring-boot-jackson2` and `spring.jackson2` (ADR 0011). JDBC only. `TenancyDataConfig` opens the app pool as `tivnox_app` and a second pool for Flyway as `tivnox_owner`. That owner is `NOSUPERUSER BYPASSRLS` (ADR 0012). `tivnox_app` is `NOBYPASSRLS`. Tests migrate as `tivnox_owner` on both PostgreSQL providers. `RlsTransactionManager.prepareTransactionalConnection` runs `set_config('app.tenant_id', …, true)` on every transaction. Empty tenant becomes the nil UUID. Do not add a query path that skips this.

Modules under `com.tivnox.server`: `shared`, `identity`, `tenancy`, `station`, `device`, `session`, `command`, `realtime`, `audit`, `mail`, `platform`. Spring Modulith is checked in `Phase1FoundationTest.modulithBoundariesHold`.

### Identity

`AuthService.login` looks up the user with `tivnox_lookup_user_by_email` (security definer, before a tenant is known). Failures return `AUTH_FAILED` with the same text whether the email exists. Rate limit returns `RATE_LIMITED` plus `Retry-After` and `retry_after`. Bean-validation failures include an `errors` map. `issue` stores only the SHA-256 of the refresh token. Reuse of a revoked token revokes the family. `requireBrowser` on refresh and logout demands header `X-Tivnox-Request: 1` and an `Origin` in `tivnox.cors.allowed-origins`.

`AuthController` returns `access_token`, `token_type`, `expires_in`. Cookie name `tivnox_refresh`, HttpOnly, Secure, SameSite=Strict, path `/api/v1/auth`.

`Me` JSON is Jackson's record names: `id`, `email`, `role`, `tenantName`, `serverTime`, `mustChangePassword`, `requireTwoFactor`, `timeScale`, `secondsPerOwnerMinute`.

`PasswordPolicy` rejects length under 12 and lines in `common-passwords.txt`. Argon2id is `Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8` (ADR 0003).

`TotpService` (ADR 0008) encrypts the owner secret with AES-GCM before `users.totp_secret_enc`. `POST /api/v1/auth/2fa/setup` stores it with `totp_enabled` still false. `/2fa/enable` checks a 6-digit code, then inserts eight SHA-256 recovery hashes (V5). Login returns `TOTP_REQUIRED` when the password is right and the code is missing. A wrong code is `TOTP_INVALID` with the text `That code is not right.` A wrong password stays `AUTH_FAILED`. Staff are forbidden by `SecurityConfig`.

`OperatorService.createTenantAndOwner` uses the Flyway datasource so it can insert before a tenant GUC exists. Invoke with `--tivnox.operator.action=create-tenant`. The same email returns the existing tenant. `create-platform-admin` inserts a `PLATFORM_ADMIN` on the reserved platform tenant. `reset-2fa` clears that admin's TOTP. `SuperAdminEnsure` runs on every start when `TIVNOX_SUPERADMIN_EMAIL` and `TIVNOX_SUPERADMIN_PASSWORD` are set. `DevSeed` (`dev` profile only) still creates the local seed when those variables are empty. See `docs/SETUP.md`.

`InviteResetService` stores SHA-256 token hashes. Invites last 48 hours. Resets last 1 hour, are single use, and revoke refresh tokens. Forgot-password answers are identical for unknown emails and are rate limited. `EmailSender` logs the link when `SMTP_HOST` is empty.

`PlatformService` lists parlors through `SECURITY DEFINER` functions (ADR 0009). `PlatformAdminService` lists and edits owners the same way (V8). Platform APIs require `PLATFORM_ADMIN`. When `tivnox.superadmin.require-2fa` is true they also require `totp_enabled`. A wrong TOTP code is `TOTP_INVALID`. `must_change_password` blocks every API except me, password, logout, and refresh. `EntitlementService` rejects new sessions and new pairings with `SUBSCRIPTION_INACTIVE` after `valid_until` plus `TIVNOX_EXPIRY_GRACE_DAYS` (default 3). A new station past `max_stations` is `STATION_LIMIT`. `plan-sweep` emails the reminder once per `valid_until` and locks idle stations after grace.

### Stations and devices

`StationService.view` builds the console object. `view_state` is `NO_DEVICE` without a device, `OFFLINE` when `last_seen_at` is older than `offline-after-seconds`, otherwise the open session state or `stations.commanded_state` (`LOCKED` or `RELEASED`). Newly paired stations are `RELEASED`. `device_health.failed` lists Setup Check ids the TV last reported. `control_level` is `FULL` only when the capability JSON contains the characters `"local_timer"`.

`DeviceService.pair` accepts `{code, name}` or `{code, station_id}`, never both. Wrong, expired, and used codes share `PAIRING_FAILED`. Device tokens are hashed. The raw token is returned once on the pairing poll.

`DeviceSocketHandler` accepts `hello`, `ack`, `state`, `heartbeat`, `event`. `state` may be `RELEASED`. `hello_ack` returns the snapshot state and `commanded_state`. Event `local_release` writes `LOCAL_RELEASE` to the audit log. Event `setup_check` stores `devices.health_json`. Anything else is `PROTOCOL`. User JWTs cannot open `/ws/device` because the handshake reads only the device token. An older Display that answers `REJECTED` to `RELEASE` causes the server to set `commanded_state` back to `LOCKED`.

### Sessions and commands

`SessionStateMachine` is pure and takes a `Clock`. `Deadlines.compute` anchors `start_at`, `paid_end_at`, and `lock_at`. `TimeScale` reads `TIVNOX_TIME_SCALE` (default 1). Scale 1 means one owner minute lasts 60 seconds. Compression is never implied by `dev` or `test`. Phase 4 tests and Playwright set scale 60 explicitly. Start returns 202 `{command_id, station}`. Start is allowed from `LOCKED` or `RELEASED`. `POST .../release` sends `RELEASE`. `LOCK_NOW` works in any state and ends an open session with `LOCKED_BY_USER`. The console must wait for `command.result` (`APPLIED`, `REJECTED`, `EXPIRED`). On that event the Console refetches the station so `pending_command` cannot stay stuck after a fast TV ack.

`CommandService.acknowledge` publishes `CommandResolved`. `ConsoleEvents` writes `{v, type: command.result, command_id, result, reason?}`. `PresenceSweeper.publishView` writes `{v, type: station.updated, station}`. `server.hello` is sent on connect with an empty payload. `station.removed` is not emitted.

db-scheduler runs `session-mirror` and the command sweep (ADR 0005). Poll interval is `TIVNOX_SCHEDULER_POLL_SECONDS`: default 5 in prod, 1 in dev and test. The TV locks from absolute deadlines in `SessionEngine.tick` and does not depend on this poll. Presence is still a Spring schedule. Pairing-request expiry and refresh-token cleanup are not db-scheduler jobs.

### Debug

Logs are one JSON line with `correlationId`. Login and device tests in `Phase2IdentityTest`, `Phase3ChannelTest`, `Phase4SessionTest`. Useful SQL as the migration role: `select id, name, archived from stations` and `select id, state, paid_end_at, lock_at from sessions where ended_at is null`. The app role sees only the tenant in `app.tenant_id`.

Simulator scenarios: `normal`, `drop-connection`, `slow-ack`, `reject-command`, `never-ack`, `reboot`, `clock-jump`, `revoked-token`, `released-boot`, `offline-local-release`, and `hold` (prints `CODE`, waits, acks).

## Console

`tivnox-console/src/lib/token.ts` holds the access token in a variable. `src/test/no-web-storage.test.ts` fails if any source file names `localStorage` or `sessionStorage`.

`api.ts` sends `credentials: "include"` and `X-Tivnox-Request: 1`. A 401 refreshes once and retries once. Concurrent 401s share one in-flight refresh so a rotated cookie is not reused. `ws.ts` takes a single-use ticket, and on reconnect the shell invalidates `["stations"]` and `["station"]`. A pending command clears when `command.result` arrives, or after 15 seconds with a visible timeout message.

Screens: `LoginPage`, `ForgotPage`, `TokenPasswordPage`, `ChangePasswordPage`, `NotFoundPage`, `MasterPage`, `StationDetail`, `AddStationDialog`, `StaffPage`, `AuditPage`, `AccountPage`, `PlatformPage`, `AdminsPage`. Router in `src/app/router.tsx`. `/platform` and `/platform/admins` are only for `PLATFORM_ADMIN`. Visual effects live in `src/components/fx/` (ADR 0014). Owner-only: add station, rename, unlink, staff, audit, settings, profile. Staff can start, extend, lock, and release. Station detail shows Device health from `device_health.failed`. The Extend toast Undo only dismisses the toast (A-35).

Invariants: do not treat HTTP 202 as success. Do not let the console pick a deadline. Remaining paid time, extra time, and booked durations are computed in `sessionTiming.ts` from `start_at`, `paid_end_at`, and `lock_at`. Do not send `name` and `station_id` together. Grace default is settings `default_grace_minutes` or 10.

Common failures: refresh 403 `CSRF` means the page origin is not `http://localhost:5173`. A missing cookie on `http://127.0.0.1` is the Secure cookie. `PAIRING_FAILED` is the same text for a bad code. Start stays disabled while the socket is down or a command is pending.

## Display

Package `com.tivnox.control`. Two Gradle modules. `tivnox-display/engine` is plain Kotlin/JVM (ADR 0007). `tivnox-display/app` is classic Views. AGP 8.13.2, compileSdk 36, minSdk 28, OkHttp 4.12.0. The installed SDK is `C:\Users\Admin\AppData\Local\Android\Sdk` (platforms android-36 and android-37.0, build-tools 35.0.0 and 36.0.0). No SDK component was downloaded.

Engine: `SessionEngine` (apply, tick, boot, syncFromServer, countdownLabel), `LocalRelease`, `ClockSync`, `Envelope`, `Deadlines`. Boot follows the Section 22 table. Deadlines stay absolute. A repeated command id returns APPLIED and does not change state. Clock moved backwards still locks.

App, unverified on a device: `KeystoreTokenStore`, `FileStateStore`, `DeviceIdentity`, `DeviceConnection` (`BuildConfig.SERVER_URL`), `WindowOverlayController` (lock overlay is focusable so Back can arrive), `AndroidAudioController`, `DeviceOwnerKiosk`, `BootReceiver` (`BOOT_COMPLETED`, `LOCKED_BOOT_COMPLETED`, `QUICKBOOT_POWERON`, exported, enabled), `DisplayService`, `MainActivity` first-run Setup Check. Overlay, audio, and kiosk are interfaces. After install the package stays stopped until the app is opened once; that cannot be fixed from inside the APK. Battery exemption is detected, not requested, because Section 13.6 lists no extra permission. Release builds block cleartext. Debug allows cleartext only for a private LAN host.

First launch draws `MainActivity` before the service starts. The window colour is `#1B2838`. `OverlayDecision` refuses the black overlay unless the device is paired, overlay permission is granted, and the engine state requires it. An unpaired device shows `UNPAIRED` and Setup Check. Logs use tag `TivnoxDisplay`. A crash is saved to `last-crash.txt` and shown on the next launch. Needs one run on the tablet. See `docs/display-first-run.md` and `docs/tablet-test-checklist.md`.

## Known gaps

No automated accessibility scan. Audit has no server-side filters. `TIVNOX_POSTGRES_EMBEDDED` is for local dev only (ADR 0006). Data lives in `TIVNOX_DATA_DIR` or `.tivnox-data`. Real TVs are not verified. Display pairing, overlay, mute, boot, Setup Check, and local release are unverified. The release APK is unsigned until the `TIVNOX_RELEASE_*` values are set. `pg_dump` was not on PATH, so backup was not run. The simulator load of 80 devices did not saturate this machine. Docker is not installed, so no image was built and no container was started. `tivnox-server/Dockerfile` is multi-stage, prod profile, no embedded PostgreSQL, uid 10001, `JAVA_TOOL_OPTIONS`, HTTP health check. `tivnox-console/Dockerfile` builds the Vite app and serves it with `nginx/nginx-unprivileged` on 8080. nginx proxies `/api`, `/ws`, and `/actuator/health` to `server:8080`. `TIVNOX_API_BASE` is written to `config.js` at container start. Compose, secrets, backup, and the unverified CI smoke test are in `docs/DOCKER.md`.
