# ADR 0002 — Access before a tenant is known

Section 6.2 requires a narrow path for credential lookup at login and for pairing, because Row Level Security hides every tenant-owned row until `app.tenant_id` is set.

`tivnox_lookup_user_by_email(text)` is `SECURITY DEFINER`, owned by the migration role, with a fixed `search_path`. `tivnox_app` may execute it and nothing else. It returns one user row by globally unique email. Pairing functions will follow the same pattern in a later migration. The application role is not the table owner and does not have `BYPASSRLS`.
