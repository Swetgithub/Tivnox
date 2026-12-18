# ADR 0012 — Migration role bypasses forced row security

Section 6.2 requires `FORCE ROW LEVEL SECURITY` and says `tivnox_app` has no `BYPASSRLS`. Forced row security also applies to the table owner. The Docker migration role `tivnox_owner` owns the tables and the `SECURITY DEFINER` functions in ADR 0002, ADR 0004, and ADR 0009.

Without `BYPASSRLS`, Flyway running as `tivnox_owner` fails on V7 with `new row violates row-level security policy for table "tenants"`, and those definer functions see no tenant rows. Local tests hid this because they migrated as the embedded superuser.

`tivnox_owner` is `NOSUPERUSER` and `BYPASSRLS`. `tivnox_app` stays `NOBYPASSRLS` and is not the table owner. Tests now migrate as `tivnox_owner` on both the embedded provider and Testcontainers.
