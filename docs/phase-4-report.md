# Phase 4 report (2026-12-12)

## Done

Session state machine, absolute UTC deadlines, start, extend, lock, history, command log, idempotency, device delivery, acknowledgements, retry, expiry, and db-scheduler mirrors. The simulator implements and was executed for `normal`, `drop-connection`, `slow-ack`, `reject-command`, `never-ack`, `reboot`, `clock-jump`, and `revoked-token`.

`gradlew test` from `tivnox-server` on 2026-12-12: **25 tests passed**, 0 failed. Embedded PostgreSQL. No Docker.

That run includes Modulith verification and the Phase 4 RLS checks. `sessions` and `commands` have row-level security enabled and forced. The app role is still `tivnox_app`. Tenant id comes from the user JWT or the device-token lookup.

Migration: `V4__sessions_commands.sql`. V1–V3 were not edited. JDBC only. No JPA, Redis, Kafka, or microservices. db-scheduler 17.3.0 is recorded in ADR 0005.

## How the acceptance checks were run

- AT-01: simulator `normal` on the test profile, where one paid minute lasts one second (A-28). The run observed STARTING, RUNNING, GRACE, EXPIRED, and LOCKED. The 60+10 reference (3600s + 600s) is `SessionStateMachineTest`, not a 70-second wall-clock run.
- AT-02: simulator `drop-connection`. The local engine locks from the anchored deadlines after the socket closes.
- AT-06 and AT-07: duplicate idempotency key returns one session; a second key while a session is active returns 409 `SESSION_ACTIVE`.
- AT-08: deadlines live on `sessions`, `scheduled_tasks` contains `session-mirror`, and calling the mirror twice after those deadlines are in the past completes the session once. This was not a killed operating-system process.
- AT-10: extend during GRACE returns to RUNNING and moves both deadlines.
- AT-11: lock while the device is offline stays `PENDING`/`SENT` and is applied after reconnect and ack.
- AT-15: a START acked after `start_at` keeps the original `paid_end_at` and `lock_at`.

## Skipped

Display (Phase 5), Console (Phase 6), and real-TV behaviour. Pairing-request expiry and refresh-token cleanup are still not db-scheduler jobs. Presence remains the existing Spring schedule. Command ack latency is counted, not a histogram.

## Assumptions used

A-05, A-06, A-07, A-08, A-16, A-18, A-28, A-29, A-30. Same idempotency key returns the original command. Only `SESSION_START` expires on its own. `LOCK_NOW` and `SESSION_EXTEND` wait for an acknowledgement.

## TODO(VERIFY)

- db-scheduler 17.3.0 on the production PostgreSQL major. Tests use embedded PostgreSQL 14.25.
- The migration role must bypass row-level security so `tivnox_due_sessions`, `tivnox_expired_commands`, and `tivnox_retry_commands` can see every tenant, same as `tivnox_stale_devices`.

## How to run

From `tivnox-server`, with `GRADLE_USER_HOME` set if the default Gradle home is too small:

`.\gradlew.bat test`

The simulator scenario test starts the server itself. A standalone simulator still needs a running server plus `TIVNOX_EMAIL` and `TIVNOX_PASSWORD`:

`node --experimental-strip-types simulator.ts --scenario normal`

from `tivnox-simulator` after `npm install`.

## Known issues

Real TVs, Keystore storage, and a deployed TLS host are not verified. The WebSocket test uses `ws://`. AT-08 does not kill the JVM. The compressed simulator session is 1 minute + 1 minute of paid and grace time, not a wall-clock 60+10.
