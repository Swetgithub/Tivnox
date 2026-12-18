# ADR 0009 — Platform admin cross-tenant reads

FR-C23 needs a platform admin to list every parlor, its stations, and the payment ledger. Forced row-level security hides every tenant-owned row until `app.tenant_id` is set. Giving `tivnox_app` `BYPASSRLS` would break SEC-08.

The platform admin belongs to one reserved platform tenant (`tenants.kind = 'PLATFORM'`). Their JWT `tid` is that tenant, so ordinary queries still see only platform rows.

Cross-tenant reads and writes go through narrow `SECURITY DEFINER` functions owned by the migration role, with a fixed `search_path`, the same pattern as ADR 0002 and ADR 0004. `tivnox_app` may `EXECUTE` those functions and nothing else. Each function returns only the columns the platform screen needs. None of them return password hashes, refresh tokens, invite secrets, or TOTP material. The application still checks `ROLE_PLATFORM_ADMIN` and TOTP before calling a function.

A dedicated database role was rejected because the app already connects as `tivnox_app`. A second login role would add a pool and a second GUC path without reducing privilege if that role also had `BYPASSRLS`.
