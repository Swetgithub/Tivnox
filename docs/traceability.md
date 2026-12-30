# Traceability

Copied from Section 19. Code and test columns are filled as phases land. "—" means not built in this sprint yet.

| Requirement | Phase | Verified by | Code | Test |
|---|---|---|---|---|
| FR-C01 default locked | 4, 5 | AT-01, AT-04 | Superseded by FR-C17. Session end still locks | Server tests plus `SessionEngineTest`. The TV screen is not verified on a device |
| FR-C02 lock now | 4, 6 | AT-11, console E2E | `SessionService.lock`, `StationDetail` | `Phase4SessionTest`. Playwright `e2e/happy-path.spec.ts` locked a paired simulator |
| FR-C03 owner starts session (paid + extra) | 4, 6 | AT-01 | `SessionService.start` | `Phase4SessionTest`, simulator `normal` |
| FR-C04 3-2-1 then unlock, timer hidden | 5 | AT-01, device matrix | `SessionEngine.countdownLabel`, `DisplayService` | `SessionEngineTest` on the JVM. Overlay on a TV is PENDING |
| FR-C05 warning + background extra time | 5 | AT-01 | `DisplayService` grace branch, `SessionEngine.tick` | `SessionEngineTest`. Popup on a TV is PENDING |
| FR-C06 Time is over then lock | 5 | AT-01 | `SessionEngine.tick` EXPIRED for 10s | `SessionEngineTest`. Not a real TV |
| FR-C07 60+10 reference | 4, 5 | AT-01 | `Deadlines`, `SessionStateMachine`, `TimeScale` | `SessionStateMachineTest` (3600s + 600s). Compression only when `TIVNOX_TIME_SCALE` is not 1 |
| FR-C08 local fail-closed timing | 5 | AT-02, 03, 13, 15 | `SessionEngine`, `FileStateStore` | `SessionEngineTest` including clock-backwards. Simulator still covers the server. Not a real TV |
| FR-C09 customer cannot exit | 7 | device matrix, 13.7 | — | — |
| FR-C10 pair once, survive reboot, no logout | 3, 5 | AT-03, AT-12 | `DeviceService`, `DeviceSocketHandler` | `Phase3ChannelTest` (server token survives reconnect and unlink). Reboot of a real TV is not verified |
| FR-C11 6-digit pairing | 3, 5, 6 | AT-09, AT-12 | `V3__stations_devices.sql`, `PairingController` | `Phase3ChannelTest` |
| FR-C12 unique name, no MAC | 3 | pairing tests | `StationNames`, `stations_tenant_name_uidx` | `Phase3ChannelTest` |
| FR-C13 login/logout, master grid, details | 2, 6 | console E2E | `AuthController`, `tivnox-console/src` | `Phase2IdentityTest`. Playwright 9 passed on 2026-12-26, including happy path, invite path, two-step login, and reduced motion. Vitest 16 passed |
| FR-C14 "No device connected" | 6 | console tests | `src/lib/stations.ts`, `StatusChip` | `src/test/stations.test.ts`, `src/test/chip.test.tsx` |
| FR-C15 multi-tenant | 1, 2, 3 | AT-05 | `V1__tenancy_identity.sql`, `V3__stations_devices.sql`, `V4__sessions_commands.sql`, `TenancyDataConfig` | `Phase1FoundationTest`, `Phase3ChannelTest`, `Phase4SessionTest` (session rows, commands, and console events) |
| FR-C16 light and fast TV app | 5 | 13.8 budgets, AT-02 | `tivnox-display` release APK | Production release APK 527117 bytes, unsigned. Idle memory and CPU are unverified |
| FR-C17 TV not locked by default; app locks when session time ends | 22 | owner decision 2026-12-18 | `SessionEngine.tick`, `SessionService` complete, `OverlayDecision` | `SessionEngineTest`, `OverlayDecisionTest`, `Phase22ReleasedTest`. Not a real TV. Needs one run on the tablet |
| FR-C18 RELEASED: normal TV, connected, Online | 22 | owner decision 2026-12-18 | `SessionService.release`, `StationService.view`, Display `RELEASED` render | `Phase22ReleasedTest`, Console chip tests. TV picture UNVERIFIED |
| FR-C19 Lock now, Release, Start from LOCKED or RELEASED, Extend | 22 | owner decision 2026-12-18 | `SessionController`, `StationDetail` | `Phase22ReleasedTest`. Playwright happy path: Release, Lock now, Start from Released. Not a real TV |
| FR-C20 boot resumes last commanded state; hello_ack carries it | 22 | owner decision 2026-12-18 | `stations.commanded_state`, `SessionEngine.boot`, `hello_ack` | `SessionEngineTest` boot rows, simulator `released-boot`. Real TV boot UNVERIFIED |
| FR-C21 local release: Back ×5 in 5 s after 30 s offline; 30 min; audit `local_release` | 22 | owner decision 2026-12-18 | `LocalRelease`, `DeviceSocketHandler`, audit `LOCAL_RELEASE` | `LocalReleaseTest`, `Phase22ReleasedTest`, simulator `offline-local-release`. Remote keys on a TV UNVERIFIED |
| FR-C22 invite-only; roles PLATFORM_ADMIN, OWNER, STAFF | 22 | owner decision 2026-12-18 | `V7`, `OperatorService`, `SecurityConfig` | `Phase22InviteTest`. No public signup route |
| FR-C23 platform admin invite, max_stations, valid_until, suspend, ledger, TOTP, EmailSender | 22 | owner decision 2026-12-18 | `PlatformController`, `PlatformAdminController`, `InviteResetService`, `EmailSender`, ADR 0009, ADR 0010, ADR 0013 | `Phase22InviteTest`, `ConsoleAdminTest`. Playwright `e2e/invite-path.spec.ts`, `e2e/console-rebuild.spec.ts` |
| FR-C24 plan expiry reminders, grace, SUBSCRIPTION_INACTIVE | 22 | owner decision 2026-12-18 | `EntitlementService`, `PlanJobs`, Console banner | `Phase22InviteTest` station limit and expired plan |
| SEC-08 tenant isolation | 1, 2 | RLS tests, AT-05 | `V1__tenancy_identity.sql`, `V3__stations_devices.sql`, `V4__sessions_commands.sql` | `Phase1FoundationTest`, `Phase3ChannelTest`, `Phase4SessionTest` |
| SEC-01, SEC-02–07, SEC-09–20 | per Section 10 | security tests, ASVS review | See `docs/security-review.md` | `Phase7TotpTest` for SEC-07. Other rows in that review |
| NFR-01 … NFR-10 | per Section 17 | load and acceptance tests | — | — |

Real-TV behaviour is not verified. Phase 0 table in Section 13.9 is still pending.

## AT-01..AT-15

| ID | How it is checked | Result on 2026-12-12 |
|---|---|---|
| AT-01 | Simulator `normal` plus `SessionStateMachineTest` for the 60+10 deadlines | Passed in `gradlew test`. Not a wall-clock 70 minutes. Not a real TV |
| AT-02 | Simulator `drop-connection` | Passed in `Phase4SessionTest`. `SessionEngine` locks from deadlines without a socket. Not run on a TV |
| AT-03 | Reboot of the TV app | Simulator `reboot` passed. `SessionEngine.boot` passed on the JVM. Real TV not verified |
| AT-04 | Locked screen on a device | Not a real TV. Console shows Locked from the server view |
| AT-05 | Cross-tenant denial | Passed in server RLS tests |
| AT-06 | Duplicate idempotency key | Passed in `Phase4SessionTest` |
| AT-07 | Second start while active | Passed in `Phase4SessionTest` (409 `SESSION_ACTIVE`) |
| AT-08 | Restart and session mirror | Passed without killing the OS process. See phase 4 report |
| AT-09 | Pairing code | Passed in `Phase3ChannelTest`. Console Playwright paired a simulator |
| AT-10 | Extend during grace | Passed in `SessionStateMachineTest` and the session test |
| AT-11 | Lock while offline, apply on reconnect | Passed in `Phase4SessionTest` |
| AT-12 | Token after reconnect, unlink | Passed in `Phase3ChannelTest`. Real power cut not verified |
| AT-13 | Clock moved backwards | Simulator `clock-jump` passed. `SessionEngineTest` locks when wall time is before lastServerTime. Not a real TV |
| AT-14 | Staff cannot pair or rename | Passed in `Phase2IdentityTest` / channel tests. Console hides owner actions by role; that hide was not a separate Playwright case |
| AT-15 | Late ack keeps original deadlines | Passed in `Phase4SessionTest` and `SessionStateMachineTest` |

