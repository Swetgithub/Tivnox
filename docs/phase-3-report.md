# Phase 3 report (2026-12-12)

## Verified

`gradlew test` from `tivnox-server` on 2026-12-12: **15 tests passed**, 0 failed. Embedded PostgreSQL. No Docker.

Covered by that run:

- Station create-on-pair, list, get, rename path, archive, and `NO_DEVICE` / `OFFLINE` / `LOCKED`.
- Six-digit pairing, 10-minute TTL, one-time device token, identical error text for wrong, expired, and reused codes, five failures then HTTP 429.
- Staff cannot pair. Another tenant gets 404 and an empty list. A cross-tenant `UPDATE` changes 0 rows.
- Device WebSocket with bearer device token, `hello` / `hello_ack`, heartbeat, reconnect, unlink `UNPAIR`, revoked token HTTP 401.
- Console ticket and `station.updated` delivered only to the owning tenant (AT-05 station and presence half).
- Modulith verification still passes.
- `contracts/openapi/tivnox-v1.yaml`, device envelope examples, console `station.updated` example.

## Not verified on hardware

Reboot of a real TV, Keystore storage, and TLS on a deployed host. The test uses `ws://` on the embedded server. Production config still has `tivnox.security.require-tls` for HTTPS when enabled.

## Deferred

- `STARTING`, `RUNNING`, `GRACE`, and `EXPIRED` need sessions (Phase 4).
- AT-05 for session commands and session events (Phase 4).
- Simulator flags in Section 14.1 (Phase 4). `tivnox-simulator/pair-and-hold.mjs` is the pair-and-hold client and was not executed against a standalone server.
- db-scheduler (Phase 4 timers).
- Device tokens do not expire by time (A-27). Revocation is unlink.

## Security

RLS is enabled and forced on `stations`, `devices`, and `console_tickets`. `pairing_requests` has no RLS and no table grant to `tivnox_app`; access is the security-definer functions in ADR 0004. The app role is still `tivnox_app`. Tenant id is taken from the user JWT or from the device-token lookup, then set with transaction-local `set_config`. Pairing requests do not accept a tenant id. Station names are not hardware ids. Audit actions recorded: `PAIR`, `UNLINK`, `RENAME`, `ARCHIVE`. Raw tokens are not written to the audit metadata.
