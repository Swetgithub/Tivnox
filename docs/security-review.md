# Security review (SEC-01 .. SEC-20)

Reviewed against the code on `feature/remaining` on 2026-12-12. "Not verified" means this pass did not prove the item. No ASVS scanner was run.

| ID | Where | Test or evidence | Status |
|---|---|---|---|
| SEC-01 | `application-prod.yml` `require-tls`; `SecurityConfig.headers` enables HSTS only when that flag is true; Display `network_security_config.xml` blocks cleartext | HSTS is off in dev and test so local http still works. A live TLS host was not connected | Partial. Config is in code. Not verified on a public host |
| SEC-02 | `PasswordPolicy`, Argon2id | `Phase2IdentityTest.passwordPolicyUsesArgon2idAndRejectsCommonOrShortPasswords` passed in the Phase 2 suite | Verified in unit test |
| SEC-03 | `AccessTokens` 15 min, `sub`, `tid`, `role`, `kid` | `Phase2IdentityTest` login JWT | Verified in unit test |
| SEC-04 | `AuthService` hash, cookie, rotate, family revoke | `Phase2IdentityTest.loginRefreshLogoutAndReuseDetection` | Verified in unit test |
| SEC-05 | `tivnox-console/src/lib/token.ts` memory only; refresh Origin + `X-Tivnox-Request` | `no-web-storage.test.ts`, `token.test.ts` | Verified by Vitest on 2026-12-12 during Phase 6 |
| SEC-06 | `SecurityConfig` role matchers. Tenant from JWT `tid` | `Phase2IdentityTest` staff 403 | Verified for the owner/staff split that exists |
| SEC-07 | `TotpService`, `V5__recovery_codes.sql`, `/api/v1/auth/2fa/*` | `Phase7TotpTest` 2 passed | Verified for enrol, encrypted secret, recovery once, staff 403. Not required for every owner before launch |
| SEC-08 | V1, V3, V4, V5, V7 forced RLS; `RlsTransactionManager`; platform reads are SECURITY DEFINER (ADR 0009), not BYPASSRLS | Phase 1, 3, 4 RLS tests; `Phase22InviteTest` | Verified in those suites |
| SEC-09 | `DeviceService` hashed device tokens; socket ignores user JWTs | `Phase3ChannelTest` | Verified on the server. Display wipe on 401 is not verified on a device |
| SEC-10 | `LoginRateLimiter`, `PairingRateLimiter` | `Phase2IdentityTest` rate limit; pairing limiter in Phase 3 | Login rate limit verified. Device message rate: check `DeviceSocketHandler` before calling it verified |
| SEC-11 | Jackson `fail-on-unknown-properties`; bean validation; JDBC parameters | `Phase2IdentityTest.loginIsRateLimitedAndUnknownFieldsAreRejected` | Unknown JSON rejected. No dynamic SQL found in the auth path |
| SEC-12 | `SecurityConfig` CSP, nosniff, frame, referrer, permissions-policy; CORS exact origins | Header config is in code. Console dev server does not send CSP (HMR). No header scan was run | Partial |
| SEC-13 | Secrets from env. Prod TOTP key has no default | No gitleaks run in this pass | Not verified by a scanner |
| SEC-14 | `AuditWriter` on login, password, TOTP, staff, pair, session | Phase 2 and Phase 4 tests assert some audit rows. TOTP enable writes `TOTP_ENABLED`. A full action list was not re-checked row by row | Partial |
| SEC-15 | JSON log pattern with `correlationId`; `CorrelationFilter` | Pattern is in `application.yml`. No log sample was captured to prove secrets are absent | Partial |
| SEC-16 | No Dependabot or image scan in `.github/workflows` yet | — | Not verified |
| SEC-17 | `allowBackup=false`; release minify; `KeystoreTokenStore`; only `MainActivity` exported | Release APK built unsigned, 505653 bytes. Signing and a device install are not verified | Partial |
| SEC-18 | `scripts/backup.ps1`, `docs/backup-restore.md` | Restore was not run in this pass unless the report says otherwise | Not verified until a restore is run |
| SEC-19 | Schema stores owner/staff email and operational rows. No customer table | Read of V1–V5 | Verified as a schema fact. Legal review is not an engineering task |
| SEC-20 | Unlink revokes the token; device 401 | `Phase3ChannelTest`. Display `DeviceConnection` clears the token on 401. Not verified on a TV | Server verified. Device wipe not verified |

Cheap gaps left open: CI has no secret or dependency scan (Phase 8 workflow); backup restore was not executed because `pg_dump` is not on PATH; HSTS and TLS were not exercised against a public host.
