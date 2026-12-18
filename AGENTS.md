# Tivnox agent guide

`Tivnox_MASTER_SPEC.md` is the only product source of truth. Read `docs/spec-index.md` for the current phase, always including Sections 0, 2, and 20.

## Naming

Human text: Tivnox. Code, packages, folders, database roles: lowercase `tivnox`. Package `com.tivnox.control`. The retired working name must not appear outside Section 1.4 of the spec.

## MUST NOT

- Identify TVs by MAC, IMEI, serial, or any hardware id.
- Type passwords on the TV, or poll except the pairing poll in Section 8.6.
- Let the TV or Console decide durations or permissions. Send absolute timestamps.
- Store tokens or passwords in plain text, or trust a client-supplied tenant id.
- Put Console access tokens in `localStorage` or `sessionStorage`.
- Add Redis, Kafka, or microservices in v1. A new library needs `docs/adr/`.
- Claim real-TV behaviour is verified. Do not push. Do not commit secrets.

## Build and test

From `tivnox-server` (embedded PostgreSQL; no Docker):

- `.\gradlew.bat test`
- `.\gradlew.bat bootJar`

CI sets `TIVNOX_PG_PROVIDER=testcontainers`. From `tivnox-simulator`: `npm test`.

## Phases

One phase at a time. Done means that phase's Section 18 definition of done and green tests. Security Section 10 applies from the first commit, except items assigned to a later phase.

## Token discipline

Do not paste the spec into chat. Read only the spec-index lines for the current phase. Read only the tail of long command output.

## Engineering charter

1. Customer first: picture the owner at the counter with a customer waiting. Every screen is obvious without explanation.
2. Never break a running station. Changes are additive and backward compatible (database, REST API, device protocol v1). A TV on an older app must keep working against the new server.
3. Fail closed for locking, fail loud for errors: no silent failures; every error shows a clear message and is logged with the correlation id.
4. Time is computed in one place (the server) and tested with table-driven cases.
5. Simple beats clever. Smallest change that fixes the root cause. No new library without an ADR.
6. Prove it: every bug fix gets a failing test first, then the fix.
7. Be honest: never claim device behaviour is verified without a real device.
8. Leave the docs better: update CHANGE-MAP, DEVELOPER-NOTES, handoff and traceability after each task.
9. Two-way doors fast, one-way doors slow: ask before changing an applied migration, the device protocol contract or a security rule.
