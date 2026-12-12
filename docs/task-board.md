# Tivnox task board

Source: Section 18. Phases 0, 5, 6, 7, and 8 are out of this sprint.

## Phase 1 — Server foundation

- [x] Repo, Gradle Kotlin DSL, Java 21, Spring Boot 3.5.16 (§5.1, §11.1)
- [x] Dockerfile and compose file authored (§15.4, §18 phase 1)
- [x] Pluggable PostgreSQL tests: embedded locally, Testcontainers in CI (A-21, SEC-08)
- [x] Flyway V1, RLS as `tivnox_app`, shared kernel, health, Modulith, CI (FR-C15, SEC-08, §6.2, §11.6)

## Phase 2 — Identity and tenancy

- [ ] Operator-created tenant and first owner (A-01, FR-C15)
- [ ] Login, refresh rotation, logout, password change (SEC-02, SEC-03, SEC-04, SEC-05, FR-C13)
- [ ] Owner/staff authorization matrix (SEC-06, A-16, AT-14)
- [ ] Login rate limit (SEC-10)
- [ ] Audit writer for auth and staff changes (SEC-14)
- [ ] Cross-tenant denial (SEC-08, FR-C15, AT-05)

## Phase 3 — Stations, pairing, device channel

- [ ] Stations, unique names, archive (FR-C12, FR-C14)
- [ ] Pairing, device tokens, unlink (FR-C10, FR-C11, SEC-09, SEC-20, AT-09, AT-12)
- [ ] Device WebSocket, presence, console stream tenant scope (FR-C15, AT-05, §8, §9.4)
- [ ] `contracts/` protocol schemas and OpenAPI (§5.4, §9.1)
- [ ] Simulator can pair and stay online (§18 phase 3)

## Phase 4 — Sessions and commands

- [ ] Pure `SessionStateMachine`, deadlines, start, extend, lock (FR-C01–FR-C08, FR-C02, FR-C07)
- [ ] Command log, idempotency, ack, retry, expiry, db-scheduler (§7.7, §8.4, §11.3)
- [ ] Simulator scenarios (A-18, §14.1)
- [ ] AT-01, AT-02, AT-06, AT-07, AT-08, AT-10, AT-11, AT-15

## Later

- [ ] Phase 0 PoC table and gate G0 (owner, physical TV)
- [ ] Phase 5 Display (FR-C04, FR-C05, FR-C06, FR-C08, FR-C09, FR-C16)
- [ ] Phase 6 Console (FR-C13, FR-C14, §12)
- [ ] Phase 7 Hardening (SEC-07, SEC-01–SEC-20)
- [ ] Phase 8 Pilot
