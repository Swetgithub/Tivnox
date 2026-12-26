# Assumptions

Defaults from Section 20. Extra rows are gaps where the spec is silent.

| ID | Default in use |
|---|---|
| A-01 | Superseded by Section 22 for invites. The first platform admin is ensured from `TIVNOX_SUPERADMIN_EMAIL` and `TIVNOX_SUPERADMIN_PASSWORD` on every start, or by operator command, or by the dev seed when those variables are empty. |
| A-02 | Android minSdk 28. Display is out of this sprint. |
| A-03 | Heartbeat 30 s. Offline after 75 s. |
| A-04 | Pairing code TTL 10 min. 5 wrong attempts per owner per 10 min. |
| A-05 | Default grace 10 min. Range 0–60 min. |
| A-06 | Paid time 1 min–12 h. Seconds only in the `dev` profile. |
| A-07 | Warning popup 10 s. Final-minute popup on by default. "Time is over" 10 s. |
| A-08 | START expires 30 s after `start_at` if the TV never acks. |
| A-09 | Access token 15 min. Refresh absolute lifetime 30 days, rotated. |
| A-10 | Console idle logout 8 h. Console app is out of this sprint. |
| A-11 | Stored UTC. Shown in the viewer's zone by the client. |
| A-12 | Dim station name on the locked TV. Display is out of this sprint. |
| A-13 | 50 tenants / 500 devices per instance. |
| A-14 | Email is globally unique. |
| A-15 | English only. Strings externalized where a UI exists. |
| A-16 | Staff: start, extend, lock. Owner: everything in the tenant. |
| A-17 | Grace shows a warning popup and no persistent countdown. |
| A-18 | Simulator is TypeScript on Node.js. |
| A-19 | Sessions and audit are kept. No purge job. |
| A-20 | Console is an installable online-only PWA. Out of this sprint. |
| A-21 | Embedded PostgreSQL locally (`io.zonky.test:embedded-postgres` 2.2.3). Testcontainers when `TIVNOX_PG_PROVIDER=testcontainers`. |
| A-22 | Flyway uses `DB_MIGRATION_USER` (table owner). The app uses `DB_USER` = `tivnox_app`. Section 11.4 names one DB user; Section 6.2 forbids that user from owning tables. The migration role is `BYPASSRLS` because `FORCE ROW LEVEL SECURITY` applies to the table owner (ADR 0012). `tivnox_app` stays `NOBYPASSRLS`. |
| A-23 | `refresh_tokens` has `tenant_id` so Section 6.1 RLS applies. Section 6.3's column sketch omitted it. |
| A-24 | Tenant settings `final_warning_enabled` and `default_grace_minutes` are columns on `tenants`. Section 6.3 has no settings table. |
| A-25 | `started_by` in the station view is the acting user's email. Section 6.3 has no display-name column. |
| A-26 | Station names are 1–80 characters, unique per tenant ignoring case, among stations that are not archived. The spec requires uniqueness and does not set a length. |
| A-27 | Device tokens have no time-to-live in Sections 8 or 10. Unlink revokes them. A revoked device is rejected with HTTP 401. |
| A-28 | `TIVNOX_TIME_SCALE` default 1 means real time. Compression is explicit. Scale 60 makes one paid minute last one second for simulator and Playwright. A profile never turns compression on. The API still takes minutes. |
| A-29 | Only `SESSION_START` expires, at `start_at` plus 30 seconds (A-08). `LOCK_NOW` and `SESSION_EXTEND` stay pending until the device acknowledges them. |
| A-30 | The same idempotency key returns the original command and does not apply a different body. |
| A-31 | Existing stations keep `commanded_state` LOCKED on the V6 upgrade so a running parlor does not unlock. Newly paired stations are RELEASED (FR-C20). |
| A-32 | If an older Display rejects `RELEASE`, the server sets the station back to LOCKED and the Console shows the rejection. |
| A-33 | Local-release constants live only in `LocalReleaseRules.kt`: Back ×5 in 5 s, offline 30 s, release 30 min. |
| A-34 | Default `max_stations` is 20. `valid_until` null means the parlor does not expire. Suspended tenants cannot log in. |
| A-35 | The Extend toast Undo dismisses the message. The extend is already committed; there is no un-extend API. |
| A-36 | Dev credentials are documented in `docs/SETUP.md`. The seed runs only on the `dev` profile and throws if `prod` is also active. |
| A-37 | An invite URL is returned to the platform admin as well as emailed, so a parlor can be opened when SMTP is off. |
| A-38 | Archive sets the parlor to `ARCHIVED` and disables the owner. History stays. There is no delete API. |
| A-39 | Direct owner create stores the founder-chosen password and defaults `must_change_password` to true. |
