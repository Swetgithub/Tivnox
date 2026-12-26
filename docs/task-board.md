# Tivnox task board

Source: Section 18. Phases 0, 5, 6, 7, and 8 are out of this sprint.

## Phase 1 — Server foundation

- [x] Repo, Gradle Kotlin DSL, Java 21, Spring Boot 3.5.16 (§5.1, §11.1)
- [x] Dockerfile and compose file authored (§15.4, §18 phase 1)
- [x] Pluggable PostgreSQL tests: embedded locally, Testcontainers in CI (A-21, SEC-08)
- [x] Flyway V1, RLS as `tivnox_app`, shared kernel, health, Modulith, CI (FR-C15, SEC-08, §6.2, §11.6)

## Phase 2 — Identity and tenancy

- [x] Operator-created tenant and first owner (A-01, FR-C15)
- [x] Login, refresh rotation, logout, password change (SEC-02, SEC-03, SEC-04, SEC-05, FR-C13)
- [x] Owner/staff authorization matrix for current endpoints (SEC-06, A-16, AT-14)
- [x] Login rate limit (SEC-10)
- [x] Audit writer for auth and staff changes (SEC-14)
- [x] Cross-tenant denial for session commands and live session events (SEC-08, FR-C15, AT-05). Station reads, writes, presence, session commands, and session events are tested.

## Phase 3 — Stations, pairing, device channel

- [x] Stations, unique names, archive (FR-C12, FR-C14). `NO_DEVICE` when nothing is linked.
- [x] Pairing, device tokens, unlink (FR-C10, FR-C11, SEC-09, SEC-20, AT-09, AT-12)
- [x] Device WebSocket, presence, console stream tenant scope (FR-C15, AT-05 station and presence half, §8, §9.4)
- [x] `contracts/` protocol schemas and OpenAPI for implemented routes (§5.4, §9.1)
- [x] Simulator scenario flags from §14.1. `tivnox-simulator/simulator.ts` runs `normal`, `drop-connection`, `slow-ack`, `reject-command`, `never-ack`, `reboot`, `clock-jump`, and `revoked-token`. `Phase4SessionTest` executed all eight against the test server.

## Phase 4 — Sessions and commands

- [x] Pure `SessionStateMachine`, deadlines, start, extend, lock (FR-C01–FR-C03, FR-C07). TV screens for FR-C04–FR-C06 and FR-C08 stay in Phase 5.
- [x] Command log, idempotency, ack, retry, expiry, db-scheduler (§7.7, §8.4, §11.3 session and command jobs)
- [x] Simulator scenarios (A-18, §14.1)
- [x] AT-01, AT-02, AT-06, AT-07, AT-08, AT-10, AT-11, AT-15 with the simulator and server tests. See `docs/phase-4-report.md` for what was not a real TV or a killed JVM.

## Later

- [ ] Phase 0 PoC table and gate G0 (owner, physical TV)
- [x] Phase 5 Display (FR-C04, FR-C05, FR-C06, FR-C08, FR-C16) as JVM tests and an APK. Real-device rows in `docs/tv-compatibility.md` are PENDING. See `docs/phase-5-report.md`.
- [x] Phase 6 Console (FR-C13, FR-C14, §12). `tivnox-console`. Vitest 6 passed. Playwright happy path 1 passed. See `docs/phase-6-report.md`. No automated WCAG scanner. 2FA screen waits for Phase 7.
- [x] Phase 7 Hardening that needs no physical TV. TOTP, security review, simulator load (80 devices, 20 ms), kiosk receiver unverified, signing docs, backup script not run (`pg_dump` missing). See `docs/phase-7-report.md`.
- [x] Phase 8 pilot files only. Dockerfile checked, workflows added, `infra/deploy` and `docs/runbook.md` written. Not deployed. Workflows were not executed. Docker is not installed here, so the image was not built.

## v1.1 Section 22

- [x] FR-C17–FR-C19 RELEASED, Release, Lock now in any state, Start from LOCKED or RELEASED. V6 migration. Older Display REJECTED RELEASE returns the station to LOCKED.
- [x] FR-C20 boot table, persist last state and deadlines, hello_ack commanded state, Setup Check, device health. Real-TV boot UNVERIFIED.
- [x] FR-C21 local release by Back ×5 while locked and offline. Constants in `LocalReleaseRules.kt`. Audit `LOCAL_RELEASE`. Remote keys UNVERIFIED.
- [x] Staging and production flavors, configurable server URL, unsigned universal APK names, `docs/tv-install.md`.
- [x] FR-C22–FR-C24 invite-only access, plan expiry, persistent dev data, Console polish. V7 migration. Real TVs still unverified.
- [x] Docker files for server, Console, compose, scripts, and the image workflow. Not built here. Docker is not installed. CI has not run.
- [x] Console rebuild 2026-12-26: env super admin, `/platform/admins`, two-step login, forced password change, UX audit 2, CSS effects. Server 49 passed. Vitest 16 passed. Playwright 9 passed.

