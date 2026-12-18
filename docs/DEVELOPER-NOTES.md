# Developer notes

Verified by reading the code on `feature/remaining` unless a line says unverified.

Section 22 (2026-12-18) is the current product rule where it conflicts with FR-C01. Implementation of RELEASED, invite-only access, and plan expiry is not in this tree yet.

## Server

JDBC only. `TenancyDataConfig` opens the app pool as `tivnox_app` and a second pool for Flyway. `RlsTransactionManager.prepareTransactionalConnection` runs `set_config('app.tenant_id', …, true)` on every transaction. Empty tenant becomes the nil UUID. Do not add a query path that skips this.

Modules under `com.tivnox.server`: `shared`, `identity`, `tenancy`, `station`, `device`, `session`, `command`, `realtime`, `audit`. Spring Modulith is checked in `Phase1FoundationTest.modulithBoundariesHold`.

### Identity

`AuthService.login` looks up the user with `tivnox_lookup_user_by_email` (security definer, before a tenant is known). Failures return `AUTH_FAILED` with the same text whether the email exists. Rate limit returns `RATE_LIMITED` plus `Retry-After` and `retry_after`. Bean-validation failures include an `errors` map. `issue` stores only the SHA-256 of the refresh token. Reuse of a revoked token revokes the family. `requireBrowser` on refresh and logout demands header `X-Tivnox-Request: 1` and an `Origin` in `tivnox.cors.allowed-origins`.

`AuthController` returns `access_token`, `token_type`, `expires_in`. Cookie name `tivnox_refresh`, HttpOnly, Secure, SameSite=Strict, path `/api/v1/auth`.

`Me` JSON is Jackson's record names: `id`, `email`, `role`, `tenantName`, `serverTime`.

`PasswordPolicy` rejects length under 12 and lines in `common-passwords.txt`. Argon2id is `Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8` (ADR 0003).

`TotpService` (ADR 0008) encrypts the owner secret with AES-GCM before `users.totp_secret_enc`. `POST /api/v1/auth/2fa/setup` stores it with `totp_enabled` still false. `/2fa/enable` checks a 6-digit code, then inserts eight SHA-256 recovery hashes (V5). Login returns `TOTP_REQUIRED` when the password is right and the code is missing. A wrong code is `AUTH_FAILED`. Staff are forbidden by `SecurityConfig`.

`OperatorService.createTenantAndOwner` uses the Flyway datasource so it can insert before a tenant GUC exists. Invoke with `--tivnox.operator.action=create-tenant`.

### Stations and devices

`StationService.view` builds the console object. `view_state` is `NO_DEVICE` without a device, `OFFLINE` when `last_seen_at` is older than `offline-after-seconds`, otherwise the open session state or `LOCKED`. `control_level` is `FULL` only when the capability JSON contains the characters `"local_timer"`.

`DeviceService.pair` accepts `{code, name}` or `{code, station_id}`, never both. Wrong, expired, and used codes share `PAIRING_FAILED`. Device tokens are hashed. The raw token is returned once on the pairing poll.

`DeviceSocketHandler` accepts `hello`, `ack`, `state`, `heartbeat`, `event`. Anything else is `PROTOCOL`. User JWTs cannot open `/ws/device` because the handshake reads only the device token.

### Sessions and commands

`SessionStateMachine` is pure and takes a `Clock`. `Deadlines.compute` anchors `start_at`, `paid_end_at`, and `lock_at`. `TimeScale` reads `TIVNOX_TIME_SCALE` (default 1). Scale 1 means one owner minute lasts 60 seconds. Compression is never implied by `dev` or `test`. Phase 4 tests and Playwright set scale 60 explicitly. Start returns 202 `{command_id, station}`. The console must wait for `command.result` (`APPLIED`, `REJECTED`, `EXPIRED`).

`CommandService.acknowledge` publishes `CommandResolved`. `ConsoleEvents` writes `{v, type: command.result, command_id, result, reason?}`. `PresenceSweeper.publishView` writes `{v, type: station.updated, station}`. `server.hello` is sent on connect with an empty payload. `station.removed` is not emitted.

db-scheduler runs `session-mirror` and the command sweep (ADR 0005). Poll interval is `TIVNOX_SCHEDULER_POLL_SECONDS`: default 5 in prod, 1 in dev and test. The TV locks from absolute deadlines in `SessionEngine.tick` and does not depend on this poll. Presence is still a Spring schedule. Pairing-request expiry and refresh-token cleanup are not db-scheduler jobs.

### Debug

Logs are one JSON line with `correlationId`. Login and device tests in `Phase2IdentityTest`, `Phase3ChannelTest`, `Phase4SessionTest`. Useful SQL as the migration role: `select id, name, archived from stations` and `select id, state, paid_end_at, lock_at from sessions where ended_at is null`. The app role sees only the tenant in `app.tenant_id`.

Simulator scenarios: `normal`, `drop-connection`, `slow-ack`, `reject-command`, `never-ack`, `reboot`, `clock-jump`, `revoked-token`, and `hold` (prints `CODE`, waits, acks).

## Console

`tivnox-console/src/lib/token.ts` holds the access token in a variable. `src/test/no-web-storage.test.ts` fails if any source file names `localStorage` or `sessionStorage`.

`api.ts` sends `credentials: "include"` and `X-Tivnox-Request: 1`. A 401 refreshes once and retries once. Concurrent 401s share one in-flight refresh so a rotated cookie is not reused. `ws.ts` takes a single-use ticket, and on reconnect the shell invalidates `["stations"]` and `["station"]`. A pending command clears when `command.result` arrives, or after 15 seconds with a visible timeout message.

Screens: `LoginPage`, `MasterPage`, `StationDetail`, `AddStationDialog`, `StaffPage`, `AuditPage`, `AccountPage`. Router in `src/app/router.tsx`. Owner-only: add station, rename, unlink, staff, audit, settings. Staff can start, extend, and lock.

Invariants: do not treat HTTP 202 as success. Do not let the console pick a deadline. Remaining paid time, extra time, and booked durations are computed in `sessionTiming.ts` from `start_at`, `paid_end_at`, and `lock_at`. Do not send `name` and `station_id` together. Grace default is settings `default_grace_minutes` or 10.

Common failures: refresh 403 `CSRF` means the page origin is not `http://localhost:5173`. A missing cookie on `http://127.0.0.1` is the Secure cookie. `PAIRING_FAILED` is the same text for a bad code. Start stays disabled while the socket is down or a command is pending.

## Display

Package `com.tivnox.control`. Two Gradle modules. `tivnox-display/engine` is plain Kotlin/JVM (ADR 0007). `tivnox-display/app` is classic Views. AGP 8.13.2, compileSdk 36, minSdk 28, OkHttp 4.12.0. The installed SDK is `C:\Users\Admin\AppData\Local\Android\Sdk` (platforms android-36 and android-37.0, build-tools 35.0.0 and 36.0.0). No SDK component was downloaded.

Engine: `SessionEngine` (apply, tick, boot, syncFromServer, countdownLabel), `ClockSync`, `Envelope`, `Deadlines`. Tests: `SessionEngineTest` 15, `ProtocolContractTest` 1, both passed on 2026-12-12. Deadlines stay absolute. A repeated command id returns APPLIED and does not change state. Boot locks when the wall clock is before `lastServerTime` or when there is no snapshot.

App, unverified on a device: `KeystoreTokenStore` (AES-GCM, alias `tivnox-device-token`), `FileStateStore` (`filesDir/session.txt`), `DeviceIdentity` (installation id and device id, not the token), `DeviceConnection` (pair, poll, WebSocket, heartbeat every 20s, backoff 1s doubling to 60s plus jitter, ack), `WindowOverlayController`, `AndroidAudioController`, `DeviceOwnerKiosk`, `BootReceiver`, `DisplayService`, `MainActivity`. Overlay, audio, and kiosk are interfaces. `DeviceOwnerKiosk.enterLockTask` returns false from the service because the context is not an Activity. Network security config blocks cleartext. Base URL in `DeviceConnection` is `https://localhost` until a real host is configured.

Debug APK built: `app-debug.apk` 6068875 bytes. Minified release APK built unsigned: `app-release-unsigned.apk` 505653 bytes. Nothing here was installed on a tablet or TV.

## Known gaps

No automated accessibility scan. Audit has no server-side filters. `TIVNOX_POSTGRES_EMBEDDED` is for local dev only (ADR 0006). Real TVs are not verified. Display pairing, overlay, mute, and boot are unverified. The release APK is unsigned until the `TIVNOX_RELEASE_*` variables are set. `pg_dump` was not on PATH, so backup was not run. The simulator load of 80 devices did not saturate this machine. The server image was not built: Docker is not installed. `tivnox-server/Dockerfile` is multi-stage, runs as uid 10001, and health-checks HTTP on localhost, so `require-tls` must stay off inside the container when TLS ends at the host.
