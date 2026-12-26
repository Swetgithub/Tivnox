# ADR 0013 — Platform admin from environment variables

The founder needs one platform login that survives a database restore, a container recreate, and a forgotten password. An operator command is easy to miss on a new host.

On every start, if `TIVNOX_SUPERADMIN_EMAIL` and `TIVNOX_SUPERADMIN_PASSWORD` are both set, the server ensures that email is an active `PLATFORM_ADMIN` and stores a fresh Argon2 hash of the password. The log line is only `super admin ensured for <email>`. A weak password fails startup. In prod, missing variables create nothing and log one warning. In dev, missing variables keep the existing seed.

`TIVNOX_SUPERADMIN_REQUIRE_2FA` defaults to true in prod and false in dev. `reset-2fa --admin-email=...` clears TOTP so a lost phone does not lock the founder out.
