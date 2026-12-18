# Tivnox contracts

Protocol version: `v1`.

- `openapi/tivnox-v1.yaml` describes the REST and WebSocket paths the server implements.
- `device-protocol/v1/` is the device and console message envelope from spec Section 8.
- Times are ISO-8601 UTC. Identifiers are UUIDs.
- Errors use `application/problem+json` with a stable `code`.
- Unknown JSON fields are rejected on REST bodies.
- Device tokens, pairing codes, poll secrets, and passwords are not log fields and are not repeated after the one-time pairing poll.
- v1 is additive. `RELEASE` is a new command. `hello_ack` may include `commanded_state`. An older Display that does not know `RELEASE` answers `REJECTED`; the server then keeps the station `LOCKED`.
- Idle station states include `RELEASED`. `SESSION_START` is allowed from `LOCKED` or `RELEASED`. `LOCK_NOW` works in any state.
