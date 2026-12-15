# ADR 0004 — Pairing and device-token lookup

Pairing starts before any tenant is known, and a device WebSocket presents a device token rather than a user JWT. Both need a narrow path around row-level security, as Section 6.2 and ADR 0002 require.

`pairing_requests` has no RLS and no grants to `tivnox_app`. The app calls security-definer functions to create a request, lock a pending code, finish a claim, poll, and record a bad code. The raw device token is held on the pairing row only until the first successful poll, then cleared. `devices.token_hash` is the credential that remains.

`tivnox_lookup_device_by_token` and `tivnox_consume_console_ticket` are the same pattern: the caller does not know the tenant until the function returns it. `tivnox_stale_devices` exists so the presence sweep can see silence across tenants without giving `tivnox_app` `BYPASSRLS`. None of these functions return password hashes, refresh tokens, or poll secrets.

Station and device stay separate Modulith modules. Pairing creates a station through a synchronous `ProvisionStation` event so the device module does not depend on the station module.
