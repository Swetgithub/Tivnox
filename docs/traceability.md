# Traceability

Copied from Section 19. Code and test columns are filled as phases land. "—" means not built in this sprint yet.

| Requirement | Phase | Verified by | Code | Test |
|---|---|---|---|---|
| FR-C01 default locked | 4, 5 | AT-01, AT-04 | `SessionStateMachine`, station view | `Phase4SessionTest`, `SessionStateMachineTest`. The TV screen is Phase 5 |
| FR-C02 lock now | 4, 6 | AT-11, console E2E | `SessionService.lock` | `Phase4SessionTest` (offline pending, ack on reconnect). Console E2E is Phase 6 |
| FR-C03 owner starts session (paid + extra) | 4, 6 | AT-01 | `SessionService.start` | `Phase4SessionTest`, simulator `normal` |
| FR-C04 3-2-1 then unlock, timer hidden | 5 | AT-01, device matrix | — | — |
| FR-C05 warning + background extra time | 5 | AT-01 | — | — |
| FR-C06 "Time is over" then lock | 5 | AT-01 | — | — |
| FR-C07 60+10 reference | 4, 5 | AT-01 | `Deadlines`, `SessionStateMachine` | `SessionStateMachineTest` (3600s + 600s). Simulator uses the compressed scale |
| FR-C08 local fail-closed timing | 5 | AT-02, 03, 13, 15 | Server sends absolute timestamps. Local engine is the simulator | Simulator `drop-connection`, `reboot`, `clock-jump`. Display is Phase 5 |
| FR-C09 customer cannot exit | 7 | device matrix, 13.7 | — | — |
| FR-C10 pair once, survive reboot, no logout | 3, 5 | AT-03, AT-12 | `DeviceService`, `DeviceSocketHandler` | `Phase3ChannelTest` (server token survives reconnect and unlink). Reboot of a real TV is not verified |
| FR-C11 6-digit pairing | 3, 5, 6 | AT-09, AT-12 | `V3__stations_devices.sql`, `PairingController` | `Phase3ChannelTest` |
| FR-C12 unique name, no MAC | 3 | pairing tests | `StationNames`, `stations_tenant_name_uidx` | `Phase3ChannelTest` |
| FR-C13 login/logout, master grid, details | 2, 6 | console E2E | `AuthController`, `AuthService` | `Phase2IdentityTest` (server login, refresh, logout, password). Console grid is Phase 6 |
| FR-C14 "No device connected" | 6 | console tests | — | — |
| FR-C15 multi-tenant | 1, 2, 3 | AT-05 | `V1__tenancy_identity.sql`, `V3__stations_devices.sql`, `V4__sessions_commands.sql`, `TenancyDataConfig` | `Phase1FoundationTest`, `Phase3ChannelTest`, `Phase4SessionTest` (session rows, commands, and console events) |
| FR-C16 light and fast TV app | 5 | 13.8 budgets, AT-02 | — | — |
| SEC-08 tenant isolation | 1, 2 | RLS tests, AT-05 | `V1__tenancy_identity.sql`, `V3__stations_devices.sql`, `V4__sessions_commands.sql` | `Phase1FoundationTest`, `Phase3ChannelTest`, `Phase4SessionTest` |
| SEC-01, SEC-02–07, SEC-09–20 | per Section 10 | security tests, ASVS review | partial: headers and prod TLS flag in `SecurityConfig`; SEC-02–06, SEC-10, SEC-14 in identity and audit | `Phase2IdentityTest` for SEC-02, SEC-03, SEC-04, SEC-05, SEC-06, SEC-10, SEC-14. SEC-07 is Phase 7 |
| NFR-01 … NFR-10 | per Section 17 | load and acceptance tests | — | — |

Real-TV behaviour is not verified. Phase 0 table in Section 13.9 is still pending.
