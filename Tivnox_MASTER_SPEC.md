# Tivnox — Master Specification (Single Source of Truth)

> **Product:** Tivnox Control System — "One platform. Every station. Total control."
> **Version:** 1.0 · **Date:** 2026-12-10
> **Audience:** any coding AI or engineer building **Tivnox Server**, **Tivnox Console**, **Tivnox Display**.
> **Status:** Approved for build. Phase 0 (PoC) is in progress. Everything else is not started.

---

## 0. HOW TO USE THIS DOCUMENT (READ FIRST — MANDATORY FOR AI)

### 0.1 Reading keywords

| Keyword | Meaning |
|---|---|
| **MUST / MUST NOT** | Absolute requirement. No exceptions. |
| **SHOULD / SHOULD NOT** | Strong default. Deviate only with a written reason in `docs/adr/`. |
| **MAY** | Optional. |

| Tag | Meaning |
|---|---|
| `[USER-STATED]` | Came directly from the product owner. Never change, drop or reinterpret. |
| `[ARCH]` | Architect decision. Follow it. |
| `[ASSUMPTION]` | Default chosen where the owner was silent. Use the default, log it in `docs/assumptions.md`, keep it configurable where cheap. |
| `[VERIFY]` | A fact that is NOT proven yet. Verify on a real device or in official docs. Never guess. |
| `[FUTURE]` | Not in v1. Do not build. Keep extension points only if this document says so. |

### 0.2 Rules for the coding AI

1. **Read the whole document before writing any code.** Then output (a) a short "Understanding summary" in your own words and (b) your implementation plan for the current phase. If the tool allows interaction, wait for confirmation.
2. **Do not invent.** If a feature, field, endpoint, screen or behavior is not in this document, do not add it. Small internal helpers needed to implement a listed feature are fine; user-visible features are not.
3. **Do not hallucinate library APIs or versions.** Check official documentation for every library you use. If you cannot verify something, write `TODO(VERIFY): <what>` in the code and list it in your phase report. Never fabricate method names, config keys or version numbers.
4. **Ambiguity:** use the default in Section 20 (Assumptions Register), record that you used it, and continue. Never silently change the core flow in Section 2.
5. **Build one phase at a time** (Section 18). A phase is finished only when its Definition of Done passes and all tests are green.
6. **Core functionality is non-negotiable.** Section 2 may not be simplified, delayed or replaced. Anything else may be simplified if needed to ship, but never at the cost of Section 2.
7. **Traceability.** Every requirement ID (FR-, NFR-, SEC-) MUST map to code and at least one test. Maintain `docs/traceability.md`.
8. **Security is not a later phase.** Items in Section 10 apply from the first commit, except those explicitly assigned to a later phase.
9. **Minimal dependencies.** Use only libraries named in this document. Adding another needs a one-paragraph justification in `docs/adr/`.
10. **Forbidden approaches** are listed in Section 4.5. Do not use them even if they look simpler.
11. **Phase report format** (end of every phase): done / skipped / assumptions used / `TODO(VERIFY)` list / how to run / how to test / known issues.
12. **Priority when sources conflict:** Section 2 (Core) > Appendix A (owner's verbatim words) > rest of this document > your own preferences.

---

## 1. PRODUCT OVERVIEW

### 1.1 Business problem `[USER-STATED]`
A friend of the product owner runs a local gaming parlor/cafe with multiple PlayStation 5 consoles. Customers pay per hour (for example 1 or 2 hours). Players ignore verbal warnings and keep playing 15–20 minutes extra, causing revenue loss.

### 1.2 Solution `[USER-STATED]`
A **software-only** system (no custom hardware, because hardware is costly):

1. An app installed on every gaming TV (**Tivnox Display**) with full control of what the TV screen shows.
2. A central server (**Tivnox Server**) that every TV app connects to.
3. An owner-only web interface (**Tivnox Console**). The customer can only ever interact with the TV, never the console.
4. The PS5 stays connected to the TV. The TV app covers the picture and mutes sound when time is over.

### 1.3 Commercial intent `[USER-STATED]`
The product will be **sold** to multiple parlor owners. Quality bar: **industry level** in security, UI/UX and implementation. One owner MUST NEVER see another owner's data or TVs.

### 1.4 Naming `[USER-STATED]`

| Item | Name |
|---|---|
| Product | Tivnox |
| Android TV app | Tivnox Display |
| Admin dashboard | Tivnox Console |
| Backend | Tivnox Server |
| Android package | `com.tivnox.control` |

**Naming rules:** the display name is "Tivnox" (capital T) and is used only in human-readable text and UI. All code identifiers, packages, folders, database roles and repo names use lowercase `tivnox` (for example `com.tivnox.control`, `com.tivnox.server`, `tivnox-server/`, `tivnox_app`). The earlier working name "Nexora" was dropped because of copyright concerns and **MUST NOT appear anywhere in the product** (code, package names, UI, build files, CI, generated docs). A throwaway PoC project from Phase 0 may still carry the old name; it is not part of the product.

### 1.5 Goals
- G1: Reliable automatic cut-off with zero staff effort.
- G2: Simple owner experience (login, see all stations at a glance, click for detail).
- G3: Secure multi-tenant SaaS foundation.
- G4: Works on as many TV types as practical (Section 4.3), without rewriting the backend per TV type.
- G5: Light enough for a 2 GB RAM TV.

### 1.6 Non-goals for v1
Billing/invoicing, customer accounts or customer data, game library control, PS5 power control, mobile native owner app (a PWA is enough), payments/subscriptions, multi-language UI beyond English (keep text externalized), Edge Gateway implementation (design only, see 4.3).

---

## 2. CORE FUNCTIONALITY (NON-NEGOTIABLE)

These are the heart of the product. A build that fails any of these has failed.

| ID | Requirement | Tag |
|---|---|---|
| **FR-C01** | Every station is **locked by default**: the TV shows a blank/black screen and sound is muted, even though the PS5 is connected. After every session ends it returns to this state. | `[USER-STATED]` |
| **FR-C02** | The owner can **lock any station instantly** from the Console with one button, in any state. | `[USER-STATED]` |
| **FR-C03** | To give a customer play time, the owner opens the Console, identifies the station (by its unique name), sets the **paid duration** and the **extra (grace) duration**, and starts the session. | `[USER-STATED]` |
| **FR-C04** | On start, the TV shows a **"Game starting 3..2..1"** countdown, then the interface **unlocks**. The running timer is **hidden on the TV** so the player does not see it while playing. | `[USER-STATED]` |
| **FR-C05** | When the paid duration ends, the TV shows a **warning**, and the **extra-time countdown starts in the background**. | `[USER-STATED]` |
| **FR-C06** | When the extra time also ends, the TV shows **"Time is over"** and then the screen **locks**. | `[USER-STATED]` |
| **FR-C07** | Reference example: paid 60 min, extra 10 min → warning at 60:00, hard cut at 70:00. | `[USER-STATED]` |
| **FR-C08** | **Timing is enforced locally on the TV** from absolute timestamps given by the server. If internet drops or the TV restarts, the lock MUST still happen on time (fail-closed). | `[ARCH]` |
| **FR-C09** | The customer MUST NOT be able to exit, close, bypass or disable the TV app during normal use (remote buttons, app switching, power cycling). Realised through kiosk mode in the hardening phase; limits of each TV type must be tested (see 13.7). | `[USER-STATED]` + `[ARCH]` |
| **FR-C10** | **TV pairing happens once.** After a TV restart or power cut, the app starts by itself, reconnects, and needs no login or setup. There is no logout button on the TV. | `[USER-STATED]` |
| **FR-C11** | Pairing uses a **6-digit code** shown on the TV and entered by the owner in the Console. No typing of passwords with a TV remote. | `[USER-STATED]` ("haa ye kar sakte hain") |
| **FR-C12** | Each TV gets a **unique name** (for example "PS5-01") and is identified by a server-issued identity, **not by MAC address**. | `[USER-STATED]` + `[ARCH]` |
| **FR-C13** | The Console has **login and logout**, a **master screen** with one small box per station showing live status, and a **detail view on click** with full status including how much time has elapsed/remains. | `[USER-STATED]` |
| **FR-C14** | If a station has no device connected, its box clearly says **"No device connected"**. | `[USER-STATED]` |
| **FR-C15** | **Multi-tenant:** many owners can use one server; an owner sees only their own stations. | `[USER-STATED]` |
| **FR-C16** | The TV app MUST stay light and fast on a 2 GB RAM TV. Network slowness MUST NOT affect timer accuracy. | `[USER-STATED]` ("jyada slow na ho tv wala app") |

---

## 3. USERS AND ROLES

| Role | Who | Can do |
|---|---|---|
| **Owner** | Parlor owner (paying customer of Tivnox) | Everything inside own tenant: stations, pairing, sessions, staff accounts, audit log |
| **Staff** | Owner's employee `[ARCH]` | Start session, extend, lock now. Cannot unlink devices, manage staff, or see settings |
| **Player** | Customer | No account. Only ever sees the TV screen. No access to server or console |
| **Platform operator** | Whoever sells Tivnox `[ARCH]` | Operational access to the platform (not a UI in v1; done through database/ops tooling). Open question: Section 20 A-01 |

---

## 4. SYSTEM ARCHITECTURE

### 4.1 Components

```
                 HTTPS + WSS (TLS)
 Owner/Staff  ─────────────────────►  ┌────────────────────────────┐
 (Tivnox Console, React PWA)          │       Tivnox Server        │
                                      │  REST API + WebSocket      │
                                      │  PostgreSQL  (RLS)         │
 TV (Tivnox Display, Android) ◄─────► │  Persistent timers         │
   WSS, device token                  └────────────────────────────┘
      │ HDMI
 PS5 (never talks to the server)
```

### 4.2 Responsibilities

| Component | Responsibility |
|---|---|
| **Server** | Source of truth for accounts, tenants, stations, devices, sessions, commands, audit. Decides deadlines. Pushes commands. Tracks online/offline. |
| **Console** | Owner interface. Shows live state, sends commands. Holds no business rules. |
| **Display** | Enforces the lock on the TV. Runs the session timer locally. Reports state. Obeys server commands. Holds no business rules except the local state machine. |

### 4.3 Device-agnostic design `[ARCH]` (goal: cover most gaming TVs)

The server controls a **Station** (logical unit, e.g. "PS5-01"). How a station is physically controlled is hidden behind an **adapter**.

| Control mode | TV types | How | v1? |
|---|---|---|---|
| **Agent (native app)** | Android TV, Google TV, Fire TV | Tivnox Display APK, local timer, overlay | **YES — build this** |
| **Agent (web app)** | Samsung Tizen, LG webOS | One shared web codebase `[VERIFY]` kiosk/overlay limits per TV | `[FUTURE]` |
| **Edge Gateway** | Any other TV | Small device/PC in the parlor LAN sends vendor-network or HDMI-CEC commands | `[FUTURE]` |

Why a gateway is needed later: most vendor TV control APIs work only inside the parlor's local network and cannot be reached from a cloud server.

**v1 MUST** keep these extension points so later modes need no backend rewrite:
- A `capabilities` set per device (`overlay`, `mute`, `power_off`, `local_timer`, `kiosk`).
- A `control_mode` field on stations (`AGENT` now, `GATEWAY` later).
- A device protocol that is transport-independent (Section 8).
- The Console shows a badge: **Full control** (agent with `local_timer`) or **Basic control** (anything else), because only Full control survives an internet outage.

### 4.4 Technology decisions `[ARCH]`

| Area | Decision | Reason |
|---|---|---|
| Style | **Modular monolith** (not microservices) | Fewer moving parts; module boundaries enforced so it can be split later |
| Live link | WebSocket over TLS now; transport hidden behind an interface so MQTT can replace it at scale | Simple now, scalable later |
| Timers | Persisted in the database, not in memory | Server restart must not lose timers |
| TV timer | Local on TV from absolute timestamps | Fail-closed under network loss |
| Cache/queue | **No Redis in v1** | Single server instance; PostgreSQL is enough |

### 4.5 FORBIDDEN approaches

- **MUST NOT** identify TVs by MAC address, IMEI, serial or any hardware identifier. (Android 10+ hides/randomizes MAC for apps.)
- **MUST NOT** type usernames/passwords on the TV.
- **MUST NOT** use HTTP polling from the TV as the main channel.
- **MUST NOT** let the TV or Console decide business rules (durations, permissions).
- **MUST NOT** send relative durations alone ("60 minutes") to the TV. Always send absolute timestamps.
- **MUST NOT** store device tokens or passwords in plain text anywhere.
- **MUST NOT** trust a tenant id sent by a client. Derive it from the authenticated identity.
- **MUST NOT** use `localStorage` for access/refresh tokens in the Console (see Section 12).
- **MUST NOT** add Redis, Kafka, microservices or any other infrastructure in v1.

---

## 5. TECHNOLOGY STACK

**Version rule:** use the **latest stable (non-preview) release at build time** of each item, pin exact versions in the build files, and never use a version number you have not verified. `[VERIFY]` applies to every version.

### 5.1 Tivnox Server `[ARCH]`

| Concern | Choice |
|---|---|
| Language/runtime | Java 21 (LTS) |
| Framework | Spring Boot 3.x (latest stable 3.x) |
| Build | Gradle (Kotlin DSL) with a version catalog |
| API | Spring Web (REST, JSON), Spring WebSocket |
| Security | Spring Security, JWT via Spring Security's built-in JWT support, Argon2id via Spring Security's `Argon2PasswordEncoder` |
| Database | PostgreSQL (latest supported major), Spring Data JPA/Hibernate, Flyway migrations |
| Module boundaries | Spring Modulith (verified in tests) |
| Persistent timers | db-scheduler (DB-backed scheduler) `[VERIFY]` compatibility with the Spring Boot version |
| API docs | springdoc-openapi, spec exported to `contracts/openapi/` |
| Observability | Spring Boot Actuator, Micrometer, JSON structured logs |
| Tests | JUnit 5, AssertJ, Spring Modulith test support, and a real PostgreSQL through a pluggable provider: Testcontainers where Docker exists (CI), embedded PostgreSQL where it does not (see A-21) |
| TOTP (2FA) | one maintained RFC 6238 library, chosen and justified in an ADR `[VERIFY]` |
| Packaging | Docker (multi-stage, non-root user, small base image) |

### 5.2 Tivnox Console `[ARCH]`

| Concern | Choice |
|---|---|
| Language | TypeScript (strict mode) |
| UI | React (latest stable), Vite |
| Routing/data | React Router, TanStack Query |
| Styling/components | Tailwind CSS + Radix UI primitives (shadcn/ui style components) |
| Forms/validation | React Hook Form + Zod |
| Realtime | native browser WebSocket wrapped in a small reconnecting client |
| PWA | vite-plugin-pwa (installable, app-shell caching only; never cache API data offline) |
| Tests | Vitest, Testing Library, Playwright (end-to-end) |
| Quality | ESLint, Prettier |

### 5.3 Tivnox Display `[ARCH]`

| Concern | Choice |
|---|---|
| Language | Kotlin (native Android) |
| UI toolkit | **Classic Android Views, not Jetpack Compose** (overlay windows live inside a Service with no lifecycle owner; Views are lighter on 2 GB RAM) |
| Min SDK | 28 `[ASSUMPTION]` (the owner's TV runs Android 12 / API 31) |
| Concurrency | Kotlin coroutines |
| Network | OkHttp WebSocket + REST |
| JSON | kotlinx.serialization |
| Secrets | token encrypted with a key held in **Android Keystore** (AES-GCM). Do not use deprecated crypto helper libraries `[VERIFY]` |
| Background | Foreground Service (`specialUse` type) + boot receiver |
| Tests | JUnit, coroutines-test |
| Extra libraries | **none** unless justified in an ADR |

### 5.4 Shared
- `contracts/` folder holds the JSON Schemas for the device protocol and the OpenAPI file. Server, Display and simulator tests MUST validate against these schemas.
- CI: GitHub Actions (build + test on every push).

---

## 6. DATA MODEL (PostgreSQL)

### 6.1 Conventions
- Primary keys: UUID. Timestamps: `timestamptz`, stored in UTC. Money is out of scope.
- Every tenant-owned table has `tenant_id uuid not null` and a **Row Level Security** policy.
- Migrations: Flyway versioned SQL (`V1__...sql`). **Never edit an applied migration**; add a new one.
- Stations are archived (`archived_at`), never hard-deleted. `audit_log` is append-only.

### 6.2 Row Level Security (MUST)
- The application connects as role `tivnox_app`: not the table owner, no `BYPASSRLS`, not superuser.
- Every tenant-owned table: `ENABLE ROW LEVEL SECURITY` **and** `FORCE ROW LEVEL SECURITY`.
- Policy: `USING (tenant_id = current_setting('app.tenant_id')::uuid)` and the same `WITH CHECK`.
- On every transaction the server runs `SET LOCAL app.tenant_id = '<uuid>'` where the uuid comes from the authenticated identity (never from the request body).
- Two flows happen before a tenant is known and need narrow, explicit access paths (dedicated DB role or `SECURITY DEFINER` functions limited to exactly this): **credential lookup at login** and **pairing requests**. Document them in an ADR.
- A test MUST prove that tenant A cannot read or write tenant B's rows even if application code forgets a `WHERE tenant_id`.

### 6.3 Tables

| Table | Key columns | Notes |
|---|---|---|
| `tenants` | id, name, status (`ACTIVE`/`SUSPENDED`), created_at | One per parlor business |
| `users` | id, tenant_id, email (globally unique, lower-cased), password_hash, role (`OWNER`/`STAFF`), totp_secret_enc, totp_enabled, status, last_login_at | Argon2id hash. TOTP secret encrypted at rest |
| `refresh_tokens` | id, user_id, family_id, token_hash, expires_at, revoked_at, replaced_by | Rotating refresh tokens with reuse detection |
| `stations` | id, tenant_id, name, control_mode (`AGENT`/`GATEWAY`), archived_at | `name` unique per tenant, case-insensitive |
| `devices` | id, tenant_id, station_id (unique, nullable), installation_id, platform, app_version, capabilities (jsonb), token_hash, paired_at, revoked_at, last_seen_at | At most one active device per station |
| `pairing_requests` | id, code, installation_id, platform, app_version, capabilities, poll_secret_hash, status (`PENDING`/`CLAIMED`/`EXPIRED`), expires_at, failed_attempts, claimed_tenant_id, claimed_device_id | **No RLS** (tenant unknown until claimed). Access only through the narrow path in 6.2 |
| `sessions` | id, tenant_id, station_id, started_by, state, paid_seconds, grace_seconds, extended_seconds, countdown_seconds, start_at, paid_end_at, lock_at, ended_at, end_reason | `end_reason`: `COMPLETED`/`LOCKED_BY_USER`/`UNPAIRED`/`ERROR` |
| `commands` | id, tenant_id, station_id, session_id, type, payload (jsonb), status (`PENDING`/`SENT`/`ACKED`/`REJECTED`/`EXPIRED`), idempotency_key, created_by, created_at, sent_at, acked_at, attempts, expires_at | Unique `(tenant_id, idempotency_key)` |
| `audit_log` | id, tenant_id, actor_type, actor_id, action, target_type, target_id, metadata (jsonb), ip, created_at | Append-only; no UPDATE/DELETE grants |

Indexes: at minimum on every foreign key, `sessions(station_id, ended_at)`, `commands(station_id, status)`, `devices(token_hash)`, `pairing_requests(code)` where status is `PENDING`.

---

## 7. SESSION STATE MACHINE AND TIMING

### 7.1 States (per station)

| State | Meaning | TV shows |
|---|---|---|
| `LOCKED` | Default. No active session. | Black screen, muted |
| `STARTING` | Session accepted, countdown running. | "Game starting 3..2..1" |
| `RUNNING` | Paid time running. | **Nothing** (overlay removed, timer hidden), sound on |
| `GRACE` | Paid time over, extra time running. | Warning popup on entry; optional final-minute popup |
| `EXPIRED` | Extra time over. | "Time is over", then returns to `LOCKED` |

Console-only derived view states: `NO_DEVICE` (station has no paired device), `OFFLINE` (device paired but not connected).

### 7.2 Transitions

| From | Trigger | To | Notes |
|---|---|---|---|
| `LOCKED` | `SESSION_START` | `STARTING` | Rejected with 409 if a session is active |
| `STARTING` | `start_at` reached | `RUNNING` | Overlay removed, sound unmuted |
| `RUNNING` | `paid_end_at` reached | `GRACE` | Warning popup (FR-C05) |
| `GRACE` | `lock_at` reached | `EXPIRED` | "Time is over" (FR-C06) |
| `EXPIRED` | display time elapsed | `LOCKED` | Session ends, `end_reason=COMPLETED` |
| any | `LOCK_NOW` | `LOCKED` | Immediate, `end_reason=LOCKED_BY_USER` (FR-C02) |
| `RUNNING`/`GRACE` | `SESSION_EXTEND` | `RUNNING` or `GRACE` | See 7.4 |
| any | `UNPAIR` | unpaired | Device wipes state and token |

### 7.3 Deadlines (all absolute, UTC)

```
issued_at     = server time when the owner presses Start
start_at      = issued_at + countdown_seconds          (default 3)
paid_end_at   = start_at + paid_seconds
lock_at       = paid_end_at + grace_seconds
```
- The server computes these once and sends them. The TV never recomputes them from durations.
- Delivery delay MUST NOT shift deadlines. If the TV receives START after `start_at`, it starts immediately and keeps the same `paid_end_at` and `lock_at`.
- The 3-2-1 animation is cosmetic and never extends paid time.

### 7.4 Extend `[ARCH]`
`SESSION_EXTEND(add_seconds)`: `paid_end_at += add_seconds`, `lock_at += add_seconds`, `extended_seconds += add_seconds`. If state was `GRACE` and the new `paid_end_at` is still in the future, the state returns to `RUNNING`. Only valid in `RUNNING` or `GRACE`.

### 7.5 Limits and defaults `[ASSUMPTION]`

| Setting | Default | Allowed range |
|---|---|---|
| `countdown_seconds` | 3 | fixed at 3 in production |
| `paid_seconds` | owner enters | 1 min – 12 h (a `dev` profile MAY allow seconds for testing) |
| `grace_seconds` | 600 (from the 60+10 example) | 0 – 60 min |
| Warning popup display time | 10 s | fixed |
| Final warning before `lock_at` | 60 s before, shown once | per-tenant on/off, default **on** |
| "Time is over" display time | 10 s | fixed |

The final-minute popup is an architect addition, not owner-stated; keep it switchable.

### 7.6 Clock handling on the TV (MUST)
1. On every connection the server sends its current time in `hello_ack`. The TV records `anchor_server_time` and `anchor_elapsed = SystemClock.elapsedRealtime()`.
2. While running, the TV computes `serverNow = anchor_server_time + (elapsedRealtime - anchor_elapsed)`. It MUST NOT depend on the wall clock for countdowns while connected, so changing the TV's date/time does not help a cheater.
3. Absolute deadlines and the last known server time are **persisted** to local storage on every change.
4. **After a reboot with no server contact:** use persisted deadlines with the wall clock. If the wall clock is earlier than the persisted last-known server time (clock moved backwards) → treat as tampering → go `LOCKED`. If no persisted active session → `LOCKED`.
5. **Fail-closed:** whenever the TV cannot decide, it locks. Reconnecting never unlocks by itself; only an authoritative `SYNC`/command from the server can.

### 7.7 Edge cases (each needs a test)
- Duplicate START (same idempotency key) → one session only.
- START while a session is active → 409, no change.
- Server restarts mid-session → timers restored from the database, no state lost.
- TV offline when `lock_at` passes → TV locks locally; server marks the session `COMPLETED` when the TV reconnects and reports.
- TV offline at START → command stays `PENDING` until expiry (`expires_at = start_at + 30 s` `[ASSUMPTION]`), then `EXPIRED`; the Console shows the failure.
- `LOCK_NOW` to an offline TV → stays pending until acked; the Console shows "pending" honestly.
- Console shows both facts when the TV is offline during a session: **OFFLINE** and "session ends locally at HH:MM".

---

## 8. DEVICE PROTOCOL AND PAIRING

### 8.1 Transport
- `wss://<host>/ws/device`, TLS only. Auth header on upgrade: `Authorization: Bearer <device_token>`. Invalid/revoked token → HTTP 401 and the device treats itself as unpaired.
- JSON text frames, UTF-8, max frame 16 KB. Protocol version in every message (`v`).

### 8.2 Envelope
```json
{ "v": 1, "type": "cmd", "id": "6f1c…uuid", "ts": "2026-12-10T12:00:00Z", "payload": { } }
```

### 8.3 Message types

| Direction | type | Purpose |
|---|---|---|
| device → server | `hello` | After connect: `device_id`, `app_version`, `capabilities`, current local `state`, active session snapshot |
| server → device | `hello_ack` | `server_time`, authoritative session snapshot (`SYNC` content), heartbeat interval |
| device → server | `heartbeat` | Every 30 s `[ASSUMPTION]`, tiny payload |
| device → server | `state` | On every local state change: `state`, `session_id`, `ts` |
| device → server | `ack` | `ref` = command id, `result` = `APPLIED`/`REJECTED`, optional `reason` |
| device → server | `event` | Diagnostics (e.g. `overlay_failed`, `mute_failed`, `permission_missing`) |
| server → device | `cmd` | Commands below |
| server → device | `error` | Protocol/auth error with `code` |

### 8.4 Commands (server → device)

| `cmd` | Payload | Device behavior |
|---|---|---|
| `SESSION_START` | `session_id, start_at, paid_end_at, lock_at, countdown_seconds, final_warning_seconds` | Begin STARTING at the right moment; persist deadlines |
| `SESSION_EXTEND` | `session_id, paid_end_at, lock_at` | Replace deadlines |
| `LOCK_NOW` | `reason` | Lock immediately, clear session |
| `SYNC` | full snapshot | Converge local state to server truth |
| `UNPAIR` | none | Wipe token and state, show pairing screen |

Rules: every `cmd` carries a unique `id`; the device MUST ack within 5 s of applying it; applying the same `id` twice MUST be harmless (idempotent). Unacked commands are re-sent after reconnect until they expire.

### 8.5 Presence and reconnection
- Server marks a device **offline** if no message arrives for 75 s (2.5 heartbeat intervals) `[ASSUMPTION]`, and pushes the change to the Console immediately.
- Device reconnects with exponential backoff (1 s doubling to 60 s max) plus random jitter. During disconnection the local timer keeps running.
- After reconnect: `hello` → `hello_ack` containing the authoritative snapshot → device converges. If the server snapshot says "no session" while the device thinks one is running, the **server wins and the device locks**.

### 8.6 Pairing flow (FR-C10/C11/C12)

1. **First launch (no token):** the app generates `installation_id` (random UUID, stored locally; **not** a hardware identifier) and calls `POST /api/v1/device/pairing/requests` with `installation_id, platform, app_version, capabilities`. Response: `pairing_request_id`, 6-digit `code`, `expires_at`, `poll_secret`.
2. The TV shows the code in large text, with the expiry. If it expires, the app silently requests a new one.
3. The TV polls `GET /api/v1/device/pairing/requests/{id}` every 3 s with header `X-Poll-Secret`. This is the **only** place polling is allowed; it is rate-limited and ends at claim/expiry.
4. **Owner** opens "Add station" in the Console, types the 6 digits and a station name (suggested next free `PS5-NN`; or selects an existing station that has no device, to replace a TV). `POST /api/v1/stations/pair {code, name | station_id}`.
5. Server validates, creates station/device, generates the **device token** (≥ 32 random bytes from a CSPRNG, base64url), stores only its hash, marks the request `CLAIMED`.
6. The next poll returns `CLAIMED` with `device_token`, `device_id`, `station_name` **exactly once**. The app stores the token encrypted via Android Keystore, opens the WebSocket, and enters `LOCKED`. The Console box appears instantly.
7. From then on, reboot or power loss needs nothing: the app auto-starts and reconnects with the token.

Code rules: numeric 6 digits, from `SecureRandom`, unique among active requests, **single use**, TTL 10 min `[ASSUMPTION]`, max 5 wrong attempts per owner account per 10 min, plus per-IP throttling, identical error text for wrong/expired/used codes (no information leak).

**Unlink (Console):** the server revokes the token immediately and sends `UNPAIR` if connected. If the TV is offline, its next connection gets 401, wipes itself and shows a fresh pairing code. The station keeps its name and history.

---

## 9. REST API AND CONSOLE LIVE STREAM

### 9.1 Conventions
- Base path `/api/v1`. JSON only. All times ISO-8601 UTC. IDs are UUIDs.
- Errors use `application/problem+json` (RFC 7807) with a stable machine-readable `code`.
- State-changing endpoints that start or change a session MUST accept an `Idempotency-Key` header (unique per tenant).
- List endpoints are paginated (`limit`, `cursor`).
- The OpenAPI file in `contracts/openapi/` MUST match the implementation; a CI test checks this.

### 9.2 Endpoints (the contract)

| Area | Method + path | Who | Purpose |
|---|---|---|---|
| Auth | `POST /auth/login` | public | email + password (+ `totp` code when enabled). Returns access token in body; sets refresh token as HttpOnly cookie |
| Auth | `POST /auth/refresh` | cookie | Rotate refresh token, return new access token |
| Auth | `POST /auth/logout` | user | Revoke refresh token family, clear cookie |
| Auth | `GET /auth/me` | user | Current user, role, tenant name, server time |
| Auth | `POST /auth/password` | user | Change own password |
| Auth | `POST /auth/2fa/setup`, `/2fa/enable`, `/2fa/disable` | owner | TOTP enrolment (SEC-07) |
| Staff | `GET /staff`, `POST /staff`, `PATCH /staff/{id}` | owner | List, create, disable/enable, reset password of staff |
| Stations | `GET /stations` | owner, staff | All stations with live `view_state` |
| Stations | `GET /stations/{id}` | owner, staff | One station with session detail |
| Stations | `POST /stations/pair` | owner | `{code, name}` or `{code, station_id}`; pairs a TV (8.6) |
| Stations | `PATCH /stations/{id}` | owner | Rename |
| Stations | `POST /stations/{id}/unlink` | owner | Revoke device (8.6) |
| Stations | `DELETE /stations/{id}` | owner | Archive (only when unlinked) |
| Sessions | `POST /stations/{id}/sessions` | owner, staff | Start: `{paid_minutes, grace_minutes}` + `Idempotency-Key` |
| Sessions | `POST /stations/{id}/sessions/current/extend` | owner, staff | `{add_minutes}` |
| Sessions | `POST /stations/{id}/lock` | owner, staff | Lock now (FR-C02) |
| Sessions | `GET /stations/{id}/sessions` | owner, staff | History (paginated) |
| Audit | `GET /audit` | owner | Filterable, paginated |
| Settings | `GET /settings`, `PATCH /settings` | owner | `final_warning_enabled`, `default_grace_minutes` only |
| Realtime | `POST /realtime/tickets` | user | Single-use ticket (valid 30 s) to open the Console WebSocket |
| Device | `POST /device/pairing/requests` | device | Start pairing (8.6) |
| Device | `GET /device/pairing/requests/{id}` | device | Poll pairing result (8.6) |
| Ops | `GET /actuator/health` | public (minimal) | Liveness/readiness. Details require auth |

Server-side rule for every command endpoint: the response is `202 Accepted` with the `command_id` and current station view; the **final result arrives over the live stream** (applied, rejected, expired). The Console MUST NOT assume success before the ack.

### 9.3 Station view (what the Console receives)
```json
{
  "id": "uuid", "name": "PS5-01", "control_mode": "AGENT",
  "control_level": "FULL",
  "view_state": "RUNNING",
  "device": { "online": true, "last_seen_at": "…", "app_version": "1.0.0" },
  "session": {
    "id": "uuid", "state": "RUNNING", "started_by": "name",
    "start_at": "…", "paid_end_at": "…", "lock_at": "…",
    "paid_seconds": 3600, "grace_seconds": 600, "extended_seconds": 0
  },
  "pending_command": null,
  "server_time": "…"
}
```
`view_state` ∈ `NO_DEVICE | OFFLINE | LOCKED | STARTING | RUNNING | GRACE | EXPIRED`. `control_level` ∈ `FULL | BASIC` (4.3). `session` is null when none.

### 9.4 Console live stream
- `wss://<host>/ws/console?ticket=<ticket>` (browsers cannot set headers on WebSocket, hence the ticket).
- Server → Console events: `station.updated` (full station view), `station.removed`, `command.result` (`command_id`, result, reason), `server.hello` (server time).
- The stream is **tenant-scoped**: a connection only ever receives events of its own tenant. Test this.
- On reconnect the Console re-fetches `GET /stations` to resync.

---

## 10. SECURITY REQUIREMENTS

Target: **OWASP ASVS Level 2** as the review checklist `[VERIFY]` current version. Items apply from Phase 1 unless a phase is named.

| ID | Requirement |
|---|---|
| **SEC-01** | TLS only (1.2 minimum, 1.3 preferred) for REST, Console WebSocket and device WebSocket. HSTS enabled. The Android app blocks cleartext traffic via network security config. |
| **SEC-02** | Passwords hashed with **Argon2id** using parameters that follow current OWASP guidance `[VERIFY]`. Minimum length 12. Reject passwords found in a common-password list. Never log or return password hashes. |
| **SEC-03** | **Access token** (JWT): short-lived (15 min), signed with a key from the secret store, carries `sub`, `tid` (tenant), `role`, `exp`. Support key id (`kid`) so keys can be rotated. |
| **SEC-04** | **Refresh token**: opaque random value, stored only as a hash, delivered as `HttpOnly; Secure; SameSite=Strict` cookie scoped to the auth path, **rotated on every use** with **reuse detection** (reuse revokes the whole family). Absolute lifetime 30 days `[ASSUMPTION]`. |
| **SEC-05** | Console keeps the access token **in memory only**; never in `localStorage`/`sessionStorage`. On page load it calls `/auth/refresh`. Refresh endpoint requires `Origin` check plus a custom header (CSRF defence). |
| **SEC-06** | **Authorization on the server for every endpoint** via role checks; tenant comes from the token, never from the request. A test matrix (role × endpoint) MUST exist. |
| **SEC-07** | **TOTP two-factor** for Owner accounts (RFC 6238), secrets encrypted at rest, one-time recovery codes. Built in Phase 7; MUST be enabled for every Owner before public launch. |
| **SEC-08** | **Tenant isolation by Row Level Security** (6.2) plus tests proving cross-tenant reads and writes fail. |
| **SEC-09** | **Device tokens**: ≥ 32 random bytes, stored hashed, revocable instantly. Device principals can use only the device WebSocket and pairing endpoints; user tokens can never open the device WebSocket, and vice versa. |
| **SEC-10** | **Rate limiting**: login (per IP and per account, progressive delay), pairing code attempts (8.6), pairing request creation, WebSocket connection attempts, device message rate. Limits in config. |
| **SEC-11** | Input validation on every request (type, length, range). Unknown JSON fields rejected. Request size limits. No dynamic SQL string concatenation. |
| **SEC-12** | Response headers: CSP (no inline scripts), `X-Content-Type-Options`, `frame-ancestors 'none'`, `Referrer-Policy`, `Permissions-Policy`. **CORS allowlist = exact Console origin**, never `*`. |
| **SEC-13** | Secrets only from environment/secret store. Nothing secret in the repository, images or logs. Secret scanning in CI (e.g. gitleaks) `[VERIFY]`. |
| **SEC-14** | **Audit log** for: login success/failure, logout, password/2FA changes, staff changes, pair, unlink, rename, session start, extend, lock, archive. Append-only. Never contains tokens, codes or passwords. |
| **SEC-15** | Logs: structured JSON with a correlation id; no tokens, passwords, pairing codes or device tokens. |
| **SEC-16** | Dependency and image scanning in CI (e.g. Dependabot + a vulnerability scanner) `[VERIFY]`. Build fails on critical findings. |
| **SEC-17** | Android release build: signed, minified (R8), no debug flags, `allowBackup=false`, only the launcher activity exported, token encrypted with Keystore. |
| **SEC-18** | Database backups daily, encrypted, with a documented and **tested restore**. |
| **SEC-19** | Privacy by minimization: v1 stores only owner/staff email, names and operational data; **no customer personal data**. Legal review for Indian data-protection law before public sale (not an engineering task). |
| **SEC-20** | Unlinked or revoked devices lose access immediately; a revoked device that reconnects gets 401 and wipes itself. |

---

## 11. TIVNOX SERVER (DETAILED SPEC)

### 11.1 Package layout (modular monolith)

Root package `com.tivnox.server`. Each module has `api/` (controllers, WebSocket handlers, DTOs), `domain/` (pure business logic, **no Spring web or JPA types**), `infra/` (JPA entities, repositories, external adapters).

```
tivnox-server/
├── build.gradle.kts · settings.gradle.kts · Dockerfile
└── src/
    ├── main/java/com/tivnox/server/
    │   ├── TivnoxServerApplication.java
    │   ├── shared/        # ids, Clock bean, errors (problem+json), tenant context, rate-limit helpers
    │   ├── identity/      # login, JWT, refresh rotation, roles, staff, 2FA
    │   ├── tenancy/       # tenants, RLS transaction hook (SET LOCAL app.tenant_id), settings
    │   ├── station/       # stations, naming, view assembly
    │   ├── device/        # devices, pairing, tokens, capabilities
    │   │   └── adapter/
    │   │       ├── agent/     # WebSocket agent adapter (build now)
    │   │       └── gateway/   # [FUTURE] port/interface only
    │   ├── session/       # SessionStateMachine (pure), deadlines, extend, lock, persisted timers
    │   ├── command/       # command log, idempotency, delivery, ack, retry, expiry
    │   ├── realtime/      # device WS gateway, console WS gateway, presence, fan-out
    │   └── audit/         # append-only audit writer + query
    ├── main/resources/
    │   ├── application.yml · application-dev.yml · application-prod.yml
    │   └── db/migration/  # V1__tenancy_identity.sql, V2__stations_devices.sql, V3__sessions_commands.sql, V4__audit.sql …
    └── test/              # unit (fake clock), module tests, integration (Testcontainers), contract tests
```

### 11.2 Rules
1. **Modules talk only through their public API or application events.** Spring Modulith verification MUST pass in CI. No module reads another module's tables.
2. `SessionStateMachine` is a **pure class** (no Spring, no database). It takes a `Clock`; tests drive time with a fake clock (for example "70 minutes in 2 seconds").
3. Never call `Instant.now()`/`System.currentTimeMillis()` directly. Inject `Clock`.
4. API DTOs are separate from entities. Never expose JPA entities.
5. Constructor injection only. Java records for DTOs and value objects.
6. Every request runs in a transaction that sets `app.tenant_id` before any query (6.2).
7. Domain events (for example `SessionStarted`, `SessionLocked`) connect modules: `session` publishes, `command` creates the command, `realtime` delivers and pushes to consoles, `audit` records.

### 11.3 Background jobs (db-scheduler, persisted)
- Session transition mirror at `paid_end_at` and `lock_at` (server truth even if TV is offline).
- Command expiry sweeper.
- Presence sweeper every 15 s (offline after 75 s of silence, 8.5).
- Pairing request expiry sweeper.
- Refresh-token cleanup.
Jobs MUST be safe to run twice (idempotent) and MUST survive restart.

### 11.4 Configuration (environment variables)
`DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SIGNING_KEY` (+ `JWT_KEY_ID`), `TOTP_ENCRYPTION_KEY`, `CORS_ALLOWED_ORIGINS`, `COOKIE_DOMAIN`, `RATE_LIMIT_*`, `SPRING_PROFILES_ACTIVE`. Provide `.env.example` (no real secrets). Profiles: `dev` (relaxed durations allowed, verbose logs), `test`, `prod` (strict). Graceful shutdown enabled.

### 11.5 Observability
Health/readiness, structured JSON logs with correlation id, Micrometer metrics: connected devices (gauge), commands created/sent/acked/rejected/expired (counters), ack latency (histogram), session transitions, login failures, rate-limit hits.

### 11.6 Definition of Done (server, any phase)
Build and all tests green · Modulith verification green · migrations apply on an empty database · OpenAPI and protocol schemas match code · no new dependency without ADR · traceability file updated · phase report written (0.2 rule 11).

---

## 12. TIVNOX CONSOLE (DETAILED SPEC)

### 12.1 Principles
Simple, fast, calm. The owner is not technical and may use a phone at the counter. **Three things first:** login/logout, the master screen, the station detail. Everything else sits in a small menu.

### 12.2 Screens

| Screen | Content | Who |
|---|---|---|
| **Login** | Email, password; second step for TOTP when enabled. Generic error text (no hint whether email exists). | all |
| **Master screen (home)** | Header: parlor name, summary line ("8 stations · 5 running · 2 locked · 1 offline"), user menu with Logout, **Add station** button (owner only). Below: responsive grid of **station boxes**. | all |
| **Station box** | Name, a status chip (icon + text + color), one short line, and a **Full control / Basic control** marker. Click opens the detail. | all |
| **Station detail** | Side panel on desktop, full-screen sheet on mobile. See 12.4. | all |
| **Add station dialog** | Enter 6-digit code, station name (suggested next `PS5-NN`) or pick an existing station without a device; success state. | owner |
| **Staff** | List, add, disable, reset password. | owner |
| **Audit log** | Table with filters. | owner |
| **Account** | Change password, 2FA setup, logout. | all |

Navigation: the master screen is home. Staff, Audit, Account live in the user menu. No other pages.

### 12.3 Station box states `[USER-STATED]` for the first two and the running timer on detail

| `view_state` | Chip text | Look | Short line |
|---|---|---|---|
| `NO_DEVICE` | No device connected | grey, dashed border | "Add a TV to this station" |
| `OFFLINE` | Offline | red-dim | "Last seen 5 min ago" (+ "Session ends locally at 18:10" if a session was running) |
| `LOCKED` | Locked | neutral | "Ready" |
| `STARTING` | Starting | blue | "Countdown" |
| `RUNNING` | Running | green | "In session" |
| `GRACE` | Extra time | amber | "Paid time over" |
| `EXPIRED` | Time over | red | "Locking" (brief) |

The box shows status only. **Elapsed/remaining time is shown on the detail view** `[USER-STATED]`. A compact time on the box MAY be added later if the owner asks.

### 12.4 Station detail content and actions
- Header: name, status chip, control level badge, online dot, last seen, app version.
- Session block (when a session exists): started by, started at, paid time, extra time, **elapsed**, **paid time remaining**, **extra time remaining**, scheduled lock time. Timers tick every second on the client from server timestamps (client syncs to `server_time`).
- Actions: **Start session** (presets 30 min, 1 h, 1.5 h, 2 h plus custom; extra time field default 10 min), **Extend** (+15, +30, +60, custom), **Lock now** (confirm dialog), **Rename** (owner), **Unlink** (owner; confirm by typing the station name), **History** (last sessions).
- Buttons are disabled when the action is invalid for the state (for example Start while running) and show why.
- After pressing an action the button shows **pending**; the result comes from `command.result`. Failures (rejected, expired, offline) show a clear message.

### 12.5 UX rules
- Live updates without reload. If the live link drops, show a banner "Reconnecting… data may be out of date" and disable action buttons until resynced.
- Status never relies on color alone (icon + text always).
- Dark theme default, light theme available; follow system setting.
- Touch targets ≥ 44 px, full keyboard navigation, visible focus, WCAG 2.1 AA contrast, semantic HTML, `aria-live` for status changes.
- Responsive from 360 px phones to 4K screens; installable PWA (app-shell cache only; **never cache API data offline**).
- All user-facing strings live in one dictionary (English only in v1) so translation is possible later.
- Empty state on first login: "No stations yet" with the three pairing steps.
- Idle logout after 8 hours `[ASSUMPTION]`.
- Initial JavaScript budget ≤ 200 KB gzipped `[ASSUMPTION]`.

### 12.6 Auth handling
Access token in memory; refresh via HttpOnly cookie (SEC-05). On `401` try one refresh, retry once, otherwise go to Login. Logout calls the server and clears all client state.

### 12.7 Layout
```
tivnox-console/src/
├── app/          # router, providers, layout, theme
├── features/
│   ├── auth/ · stations/ · pairing/ · sessions/ · staff/ · audit/ · account/
├── components/   # StationCard, StatusChip, ConfirmDialog, Banner, TimerText …
├── lib/          # api client, ws client (reconnect + resync), time sync, i18n dictionary
└── styles/
```

### 12.8 Definition of Done (console)
Type-check, lint and tests green · every screen has loading, empty, error states · every state in 12.3 verified against the simulator · accessibility check passed · no token in browser storage (test) · Playwright happy path green (login → add station → start → lock).

---

## 13. TIVNOX DISPLAY (ANDROID TV APP, DETAILED SPEC)

### 13.1 Constraints
Target TV: 4 CPU cores, 2 GB RAM, Android 12, Full HD. Other Android-family TVs must work. The customer holds the remote. Settings screens may be missing on TVs. The app MUST be small and light (FR-C16).

### 13.2 Screens and visuals

| App state | Visual |
|---|---|
| Unpaired | Large 6-digit code, short instruction, expiry, station-agnostic |
| `LOCKED` | Solid black, sound muted. A **very dim** footer (station name + connection dot) so staff can diagnose `[ASSUMPTION]` |
| `STARTING` | "Game starting" and countdown "3 … 2 … 1" |
| `RUNNING` | **No overlay at all**, timer hidden, sound on |
| `GRACE` entry | Warning popup, for example "Your paid time is over. You have 10 minutes extra." Auto-hides after 10 s |
| Final minute (optional) | One popup "1 minute left" |
| `EXPIRED` | "Time is over" for 10 s, then plain `LOCKED` |

No persistent grace countdown is shown (`A-17`); the popup states the extra minutes. Text only. No images or animations beyond the 3-2-1 text.

### 13.3 Components

| Component | Responsibility |
|---|---|
| `BootReceiver` | Starts the service after boot |
| `DisplayService` | Foreground service, owns everything below |
| `SessionEngine` | **Pure Kotlin** local state machine, driven by deadlines and an injected clock |
| `ClockSync` | Anchors server time to `elapsedRealtime` (7.6) |
| `ConnectionManager` | OkHttp WebSocket, heartbeat, backoff with jitter, ack sending |
| `PairingManager` | Pairing flow (8.6) |
| `TokenStore` | Keystore-backed encrypted token |
| `StateStore` | Persists deadlines, last known server time, state |
| `OverlayController` | WindowManager overlay views (black layer, message layer) |
| `AudioController` | Mute/unmute |
| `Diagnostics` | Sends `event` messages (permission missing, overlay or mute failure) |
| `MainActivity` | Launcher entry; shows pairing or a minimal status screen; no settings, no exit path |

### 13.4 Overlay rules
Opaque full-screen overlay window (`TYPE_APPLICATION_OVERLAY`). The overlay MUST be created from the service, MUST NOT depend on an Activity being visible, and MUST be removed completely during `RUNNING` so gameplay is untouched.

### 13.5 Audio
Mute with the platform audio manager and **verify**: after muting, read back the mute state and report it. HDMI audio may be controlled by the TV rather than Android `[VERIFY]` (Phase 0). If Phase 0 shows muting is ineffective on the HDMI path, stop and escalate (see 13.9 gate).

### 13.6 Permissions and manifest
- Permissions: `INTERNET`, `ACCESS_NETWORK_STATE`, `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `RECEIVE_BOOT_COMPLETED`, `POST_NOTIFICATIONS`. Nothing else.
- Launcher: `LEANBACK_LAUNCHER` **with a 320×180 `android:banner`** (the build fails without it) and a normal `LAUNCHER` category so the APK can also be tested on a tablet.
- `uses-feature` for `leanback` and `touchscreen` with `required="false"`.
- The overlay permission screen may not exist on TVs. Grant methods: ADB `appops set <package> SYSTEM_ALERT_WINDOW allow`, or Device Owner provisioning (13.7). The app MUST detect a missing permission and report `permission_missing`.

### 13.7 Kiosk and hardening (Phase 7) and known bypass risks
- **Device Owner + Lock Task mode** via ADB provisioning on a fresh device with no accounts `[VERIFY]` per TV model. Goal: block Home/Recents, prevent app exit, allow silent updates.
- Key handling: the app can only block keys Android delivers to it. **Hardware buttons handled by the TV firmware (for example Source/Input, Power) cannot be blocked by any app.** Record per-model results in `docs/tv-compatibility.md`.
- **Boot window risk:** between power-on and the app starting, the TV may show the PS5 picture. Measure boot-to-lock time on each model; document it. Software cannot remove this gap.
- Starting a foreground service from a boot receiver on Android 12+ `[VERIFY]` behavior per model.
- Customer unplugging/power-cycling: after boot the app starts in `LOCKED`, which defeats restart tricks except for the boot window above.

### 13.8 Performance budgets `[ASSUMPTION]`
Release APK ≤ 5 MB · idle memory ≤ 80 MB · idle CPU near zero · heartbeat payload ≈ 100 bytes · no work on the main thread beyond UI.

### 13.9 Phase 0 status and **gate G0**
Built so far: a throwaway PoC app with buttons for overlay on/off, mute/unmute, lock after 10 s (mute + overlay), block-keys on/off, unlock and stop. **Results are not yet known.** Fill this table before Phase 5:

| Question | Tablet | TV launcher | TV + laptop HDMI | TV + PS5 |
|---|---|---|---|---|
| Overlay covers HDMI video? | – | – | **PENDING** | **PENDING** |
| Sound actually muted? | **PENDING** | **PENDING** | **PENDING** | **PENDING** |
| Which remote keys reach the app? Does Home escape? | – | **PENDING** | **PENDING** | **PENDING** |
| 10 s lock timer works from background? | **PENDING** | **PENDING** | – | – |

**Gate G0:** if the overlay does **not** cover HDMI video or muting does **not** work on a target TV model, **stop all further Display work for that model** and report to the product owner. Do not invent a workaround. Candidate directions to propose (not to build without approval): the Edge Gateway path (HDMI-CEC / vendor network commands), or a different TV model list.

### 13.10 Package layout
```
tivnox-display/app/src/main/java/com/tivnox/control/
├── boot/ · service/ · session/ (SessionEngine, StateStore) · net/ (ConnectionManager, protocol models)
├── pairing/ · overlay/ · audio/ · security/ (TokenStore) · time/ (ClockSync) · diagnostics/
└── ui/ (MainActivity, pairing screen)
```

### 13.11 Definition of Done (display)
Unit tests for `SessionEngine` with fake clock covering every transition and every edge case in 7.7 · instrumented test on tablet · manual matrix on real TV (laptop HDMI first, PS5 last) recorded in `docs/tv-compatibility.md` · reboot test · airplane-mode test (lock still fires on time) · release build signed.

---

## 14. SIMULATOR AND FUTURE EDGE GATEWAY

### 14.1 Tivnox Simulator (build in Phase 4, before the real TV app)
A command-line tool `tivnox-simulator/` (TypeScript on Node.js `[ASSUMPTION]`, because the repository already needs Node for the Console) that pretends to be many TVs.

It MUST:
- Pair N fake devices using the real pairing API and keep their tokens in a local file.
- Speak the real device protocol over WebSocket and **validate every message against `contracts/device-protocol/v1`**.
- Implement the same local state machine rules as 7.2/7.3/7.6 so the server and Console can be tested with 10+ stations without hardware.
- Support scenarios by flag: `normal`, `drop-connection`, `slow-ack`, `reject-command`, `never-ack`, `reboot` (restart with persisted state), `clock-jump`, `revoked-token`.
- Run in compressed time (for example 60+10 minutes in 70 seconds) using the `dev` profile of the server.

### 14.2 Edge Gateway `[FUTURE]` — design constraint only
Do **not** build it in v1. Only guarantee the extension points in 4.3: station `control_mode`, device `capabilities`, and a transport-independent protocol. A gateway will connect as a special device that represents many stations and translates commands to vendor network APIs or HDMI-CEC. It will always be labelled **Basic control** in the Console.

---

## 15. INFRASTRUCTURE, CI/CD AND DEPLOYMENT

### 15.1 Environments

| Environment | Purpose | How |
|---|---|---|
| Local | Development | `docker compose up` starts PostgreSQL and the server; Console via `npm run dev` |
| CI | Every push/PR | GitHub Actions |
| Pilot | Free tier for the first parlor(s) | See 15.3 |
| Production | Paying customers | Paid always-on instance, managed PostgreSQL with backups |

### 15.2 CI/CD (GitHub Actions)
- `server`: build, unit + module + integration tests (Testcontainers), Modulith verification, OpenAPI drift check, Docker image build, vulnerability scan.
- `console`: install, type-check, lint, unit tests, build, bundle-size check, Playwright smoke test against the simulator.
- `display`: lint, unit tests, assemble debug and release; release signing via CI secrets.
- `security`: secret scan and dependency audit on every PR.
- Trunk-based development, pull requests with all checks green, SemVer for each component, **protocol version tracked separately** (`v1`). Conventional commit messages.

### 15.3 Free-tier pilot plan `[VERIFY]` every limit before relying on it

| Part | Suggested free option | Caveat |
|---|---|---|
| Server | A free container host | Free instances often **sleep when idle**, so the first Console action after a quiet period can be slow. TV locks stay correct because the timer is local. Use a keep-alive ping for the pilot only |
| Database | A free managed PostgreSQL tier | Check storage, connection and expiry limits |
| Console | Static hosting (for example Cloudflare Pages) | Serverless platforms are **not** for the WebSocket server; host only the static Console there |
| APK | HTTPS download link, sideloaded with ADB or a downloader app | Play Store distribution is `[FUTURE]` |
| TLS/domain | Provider-managed certificates, free subdomain for the pilot | A real domain before paid customers |

Paying customers MUST move to an always-on paid instance (no cold starts) with automated database backups (SEC-18).

### 15.4 Docker rules
Multi-stage build, non-root user, minimal runtime image, health check, configuration only through environment variables, no secrets baked into images.

---

## 16. TESTING STRATEGY

| Level | What | Tools |
|---|---|---|
| Unit | `SessionStateMachine`, `SessionEngine`, deadline math, clock handling, validators | JUnit + fake `Clock`; Kotlin JUnit + coroutines-test |
| Module | Each server module through its public API | Spring Boot tests, Modulith |
| Integration | Real PostgreSQL, RLS, migrations, WebSocket flows | Testcontainers (CI / Docker available) or embedded PostgreSQL (local, no Docker); same tests, same migrations |
| Contract | Every protocol message and REST response validated against `contracts/` | JSON Schema validation in server, simulator and display tests |
| End to end | Console ↔ Server ↔ Simulator | Playwright + simulator |
| Device | Real hardware matrix | Manual, recorded in `docs/tv-compatibility.md` |
| Security | Role × endpoint matrix, tenant isolation, brute force, token misuse, header checks | Automated tests + checklist |
| Load | 500 simulated devices, command bursts | Simulator |

### 16.1 Device test order (cheapest first)
1. Unit and simulator tests. 2. Android emulator or the tablet. 3. Real TV launcher. 4. Real TV with **laptop on HDMI** acting as the console. 5. Real PS5 last.

### 16.2 Acceptance scenarios (all MUST pass before pilot)

| ID | Scenario | Expected |
|---|---|---|
| AT-01 | Happy path: start 60+10 (compressed in dev) | 3-2-1 → unlocked, timer hidden → warning at paid end → "Time is over" at lock → locked. Console states follow live |
| AT-02 | Internet cut during `RUNNING` | TV still locks at `lock_at`; Console shows OFFLINE + "ends locally at"; on reconnect state converges |
| AT-03 | TV reboot during `RUNNING` | App auto-starts; resumes from persisted deadlines or locks; never unlocks without a valid session |
| AT-04 | TV reboot with no session | Starts `LOCKED` |
| AT-05 | Tenant A tries tenant B's station ids/events | Denied; A's live stream never carries B's events |
| AT-06 | Duplicate Start (same idempotency key) | Exactly one session |
| AT-07 | Start while running | 409, no change |
| AT-08 | Server restart mid-session | Timers restored from DB; no lost or duplicated transition |
| AT-09 | Pairing brute force (wrong codes) | Rate-limited, generic errors, code cannot be guessed |
| AT-10 | Extend during `GRACE` | Returns to `RUNNING` with new deadlines |
| AT-11 | Lock now to an offline TV | Shown as pending; applied on reconnect; TV also locks at `lock_at` if earlier |
| AT-12 | Unlink online and offline TV | Token revoked at once; TV wipes and shows a new code |
| AT-13 | TV clock moved backwards while offline | TV locks (7.6) |
| AT-14 | Staff attempts owner-only actions | 403 for each |
| AT-15 | Delivery delay of START | Deadlines unchanged; TV starts late but ends on time |

---

## 17. NON-FUNCTIONAL REQUIREMENTS

| ID | Requirement | Tag |
|---|---|---|
| **NFR-01** | Command from Console to applied-ack on a healthy network: p95 under 1 s | `[ASSUMPTION]` |
| **NFR-02** | Console reflects any station change within 1 s | `[ASSUMPTION]` |
| **NFR-03** | TV lock occurs within ±1 s of `lock_at`, independent of network quality | `[ARCH]` |
| **NFR-04** | TV app reconnects automatically after any outage, within 60 s of network return | `[ASSUMPTION]` |
| **NFR-05** | Server restart loses no timer and no session | `[ARCH]` |
| **NFR-06** | v1 scale target: 50 tenants, 500 connected devices on one small instance | `[ASSUMPTION]` |
| **NFR-07** | Availability target 99.5 % monthly in production; backups RPO 24 h, RTO 4 h | `[ASSUMPTION]` |
| **NFR-08** | Console supports the latest two versions of Chrome, Edge, Safari, Firefox and mobile Chrome/Safari | `[ASSUMPTION]` |
| **NFR-09** | Display budgets in 13.8 are met | `[ASSUMPTION]` |
| **NFR-10** | Every state change and every command outcome is observable in logs and metrics | `[ARCH]` |

---

## 18. BUILD PHASES (ONE AT A TIME)

Do not start a phase before the previous Definition of Done is met. Server phases 1–4 and the Console (Phase 6) can be built in parallel once Phase 4 exists, because the simulator replaces real TVs.

| Phase | Name | Scope | Definition of Done |
|---|---|---|---|
| **0** | PoC (in progress) | Throwaway Android app: overlay, mute, key behavior, lock timer | Table in 13.9 filled for tablet, TV, TV + laptop HDMI, TV + PS5. **Gate G0 decided** |
| **1** | Server foundation | Repo, Gradle, Dockerfile and compose file (authored; running them needs Docker), pluggable PostgreSQL test provider (A-21), Flyway V1, RLS framework, shared kernel, health, CI, Modulith verification | App boots against PostgreSQL (embedded or Docker), migrations run, RLS test passes, CI green |
| **2** | Identity and tenancy | Operator-created tenants, owner/staff, login, refresh rotation, roles, rate limits, audit writer | SEC-02..06, SEC-08, SEC-10, SEC-14 tests pass; AT-05, AT-14 |
| **3** | Stations, pairing, device channel | Stations, pairing flow, device tokens, device WebSocket, presence, console stream | AT-09, AT-12; protocol schemas in `contracts/`; simulator can pair and stay online |
| **4** | Sessions and commands | State machine, deadlines, start/extend/lock, command log, ack, retry, expiry, persisted timers, **simulator** | AT-01, 02, 06, 07, 08, 10, 11, 15 with simulator |
| **5** | Display app | Everything in 13 except kiosk | 13.11 passed on tablet and TV; AT-03, 04, 13 |
| **6** | Console | Everything in 12 | 12.8 passed; end-to-end with simulator and real Display |
| **7** | Hardening | Kiosk/Device Owner, TOTP 2FA (SEC-07), signed release, load test, security review against ASVS L2, backup/restore drill | SEC-01..20 all verified; per-model matrix filled |
| **8** | Deploy and pilot | Pilot hosting, real parlor trial (1–2 TVs, then more) | All AT-* pass on real hardware; owner sign-off |

---

## 19. TRACEABILITY AND COMPLETENESS CHECKLIST

The AI MUST copy this table to `docs/traceability.md` and fill the code and test columns.

| Requirement | Phase | Verified by |
|---|---|---|
| FR-C01 default locked | 4, 5 | AT-01, AT-04 |
| FR-C02 lock now | 4, 6 | AT-11, console E2E |
| FR-C03 owner starts session (paid + extra) | 4, 6 | AT-01 |
| FR-C04 3-2-1 then unlock, timer hidden | 5 | AT-01, device matrix |
| FR-C05 warning + background extra time | 5 | AT-01 |
| FR-C06 "Time is over" then lock | 5 | AT-01 |
| FR-C07 60+10 reference | 4, 5 | AT-01 |
| FR-C08 local fail-closed timing | 5 | AT-02, 03, 13, 15 |
| FR-C09 customer cannot exit | 7 | device matrix, 13.7 |
| FR-C10 pair once, survive reboot, no logout | 3, 5 | AT-03, AT-12 |
| FR-C11 6-digit pairing | 3, 5, 6 | AT-09, AT-12 |
| FR-C12 unique name, no MAC | 3 | pairing tests |
| FR-C13 login/logout, master grid, details | 2, 6 | console E2E |
| FR-C14 "No device connected" | 6 | console tests |
| FR-C15 multi-tenant | 1, 2, 3 | AT-05 |
| FR-C16 light and fast TV app | 5 | 13.8 budgets, AT-02 |
| SEC-01 … SEC-20 | per Section 10 | security tests, ASVS review |
| NFR-01 … NFR-10 | per Section 17 | load and acceptance tests |

**Before saying "done", the AI MUST confirm each item:** all FR-C01…C16 implemented and tested · every state in 7.1 reachable and tested · every command in 8.4 implemented on server, simulator and display · every endpoint in 9.2 implemented, in OpenAPI, and covered by the role matrix · every screen in 12.2 built with loading/empty/error states · Phase 0 table filled · assumptions logged · no `TODO(VERIFY)` left unresolved without being listed in the report · the old working name (see 1.4) does not appear in code, build files, UI or any document other than 1.4 of this specification.

---

## 20. ASSUMPTIONS REGISTER

Use these defaults. If the owner decides otherwise, update this table first, then the code.

| ID | Assumption (default) |
|---|---|
| A-01 | Tenants and the first Owner are **created by the platform operator** (CLI or secured internal tool). Public sign-up, email verification and email-based password reset are `[FUTURE]`; v1 password reset is done by the operator or, for staff, by the Owner |
| A-02 | Android `minSdk` 28 |
| A-03 | Heartbeat 30 s; device offline after 75 s of silence |
| A-04 | Pairing code TTL 10 min; 5 wrong attempts per owner per 10 min |
| A-05 | Default extra (grace) time 10 min; range 0–60 min |
| A-06 | Paid time range 1 min – 12 h (seconds allowed only in `dev` profile) |
| A-07 | Warning popup 10 s; final-minute popup on by default (switchable per tenant); "Time is over" shown 10 s |
| A-08 | START command expires 30 s after `start_at` if the TV never acks |
| A-09 | Access token 15 min; refresh token absolute lifetime 30 days with rotation |
| A-10 | Console idle logout after 8 h |
| A-11 | Times stored in UTC, shown in the viewer's local time zone |
| A-12 | Locked screen shows a very dim station name and connection dot |
| A-13 | Scale target 50 tenants / 500 devices per instance |
| A-14 | Email is globally unique across tenants |
| A-15 | UI language English only in v1; all strings externalized |
| A-16 | Staff can start, extend and lock; Owner can do everything |
| A-17 | During extra time the TV shows the warning popup (stating the extra minutes) but **no persistent countdown**; the countdown runs in the background. *This is the reading of the owner's words "extra wala time countdown peeche trigger ho jaaye". Confirm with the owner* |
| A-18 | Simulator written in TypeScript on Node.js |
| A-19 | Sessions and audit records kept indefinitely in v1 (purge job `[FUTURE]`) |
| A-20 | Console is an installable PWA, online only |
| A-21 | The development PC may have no Docker (and little disk space). Integration tests MUST obtain PostgreSQL through one pluggable provider: Testcontainers when Docker is available, otherwise an embedded PostgreSQL distribution `[VERIFY]` library choice and Spring Boot compatibility (record it in an ADR). Both paths run the same Flyway migrations and the same tests, including the RLS isolation tests. CI on GitHub Actions uses Testcontainers |

---

## 21. OPEN DECISIONS FOR THE PRODUCT OWNER (NOT BLOCKERS)

| ID | Question | Why it matters |
|---|---|---|
| OD-01 | Which TV brands/models are in the first parlor and in the target market? | Decides whether Android-family TVs are enough or Tizen/webOS/Gateway must follow |
| OD-02 | Is the name "Tivnox" cleared (trademark search, domain, Android package, app stores)? | The rename was made for copyright reasons; clearance is a legal/branding task, not an engineering one |
| OD-03 | Should on-TV messages also be in Hindi? | Text is externalized; adding a language is cheap if known early |
| OD-04 | Should the TV show a visible countdown during extra time? (A-17) | Changes the TV screen in `GRACE` |
| OD-05 | When do public sign-up, billing and subscriptions start? | Planned `[FUTURE]` work (Razorpay is a candidate) |
| OD-06 | Hosting region and budget for production | India region reduces latency; affects cost |

---

## APPENDIX A — OWNER'S ORIGINAL WORDS (VERBATIM, HINGLISH)

These are the source of truth for intent. Where this Appendix and any other section disagree, this Appendix wins (0.2 rule 12). One owner request was later refined: the owner first suggested MAC-address identification, then explicitly asked for the market best practice instead; therefore FR-C12 uses a server-issued identity and pairing code.

### A.1 Project brief
> ab sunn jo hum next project banayenge uska purpose hai ki usko mujhe sell karna hai , saare security aspects , ui/ux aur implementation ekdum industry level hona chahiye !!
> lets disscuss the project first !!
> Context & Business Problem:
> My friend runs a local gaming parlor/cafe with multiple PlayStation 5 (PS5) consoles. Customers pay to play on an hourly basis (e.g., 1 or 2 hours). However, players frequently ignore verbal warnings and continue playing for an extra 15–20 minutes after their paid time ends, causing revenue loss.
> Desired Workflow:
> We need an automated system for each PS5 station that executes the following sequence without manual intervention from the staff:
>
> 1. At the 60-minute mark: Trigger an on-screen warning/popup or alert letting the player know their 1 hour is up.
> 2. Grace Period: Allow a 10-minute grace/overtime buffer (or pause/interrupt gameplay briefly).
> 3. At the 70-minute mark (1 hr 10 mins): Automatically cut off the session so the player can no longer play (e.g., screen turns off, HDMI signal cuts, or console goes into rest mode).
>
> ab dekh iske liye hardware bana sakte hain vo costly hai issliye hum vo sub kuchh nahi karenge , simply great idea ye hai ki
>
> 1. ek powerfull dekstop/tv app ho saare tv pe install ho jaaye(client-  jo game khelega) .
> 2. uss app ko tv ka poora access ho .
> 3. saare app apne unique mac address se mapped ho
> 4. ek server bhi ho jisse  saare apps connected ho(owner - cleint ko access sirf server ke interface hi kar paaye) !
> 5. server ka bhi ek achha ui/ux wala interface ho.
>
> note:- app jaise hi tv mein aaye aur login id aur password daale server se connect ho jaaye aur ek unique naam allot ho jaaye uss perticular tv ko.
>
> flow
>
> 1. ps 5 conected jarur ho lekin fir bhi screen blank ho (ye bhi ek button aaayega server interface pe- screen lock karne ka).
> 2. ab jab bhi game client ko allot karna ho to subse pehle server ke interface pe jaake (unique mac address se identify kar le aur owner apne server ke end se timer set kare + extra time kitna dena hai vo put kare)
> 3. timer ser karte hi client ke tv pe apne app "Game starting 3..2..1." ka timer deke interface unlock ho jaaye lekin timer hide rahe taaki game khelte waqt timer na dikhe .
> 4. timer khatam hone ke bad ek , warning aaaye aur extra wala time countdown peeche trigger ho jaaye .  fir vo bhi khatam hone ke baad screen pe warning aaye "time is over ", aur screen lock ho jaaye .
>
> ye desired flow hai lekin isme jo bhi market mein best practice hai waisa hi karenge (jaise mac ki jagah kisi aur cheej se alag alag tv ko command bhejna ).
>
> agar mujhe multiple owners ko server dena hai to ek owner ko dusre owner ke tv na dikhein.
> jo bhi techstack subse best suited ho vo karna hai !!

### A.2 Interface simplicity
> dekh bahot jyada hi simple interface rahega , login logout ,ek master display jispe saare system ka status chhote chhote boxes mein dikhega (agar koi display connected na ho to bataye now device connected aisa kuchh kar jaise best ho) aur click karne pe saara details, ab under gaye to status(timer kitna hua).
>
> display (tv pe) sirf login logout hua uske baad tv band hone ke baad logout bass na ho uske baad humko display kuchh change karne ka jaurat na pade!!

### A.3 TV app speed concern
> ab dekh server jo hai yaaani JIspe ye tv data post karega (vaise to kuchh jyada hai nahi post karaane ko to isko kisi aur tareeke se controll karna hai ?) best practice kya hai ??bass mera itna concern ki jyada slow na ho tv wala app

### A.4 Coverage goal
> backend ko aise rakhte hain jisme 90% of the gaming tv's cover ho jaayein !!

### A.5 Pairing decision
After the architect proposed a 6-digit pairing code instead of typing credentials on the TV remote, the owner replied: "haa ye kar sakte hain!!"

### A.6 Brand
> Product: **Tivnox** (an earlier working name was dropped because of copyright concerns); Android TV app: Display; Admin dashboard: Console; Backend: Server. Tagline: "One platform. Every station. Total control."

### A.7 Quality requirements for this document `[USER-STATED]`
Best market-standard apps; any coding AI must be able to follow it step by step without missing anything; no hallucinated ideas; overall best quality but **zero compromise on the core functionality** (Section 2).

---

## APPENDIX B — OWNER'S TEST HARDWARE

| Item | Value |
|---|---|
| Test TV | 43-inch Full HD (1920×1080), 60 Hz, Android 12 (API 31), 4 CPU cores, 2 GPU cores, 2 GB RAM, 16 GB storage, Wi-Fi, Ethernet, HDMI, screen mirroring |
| Test tablet | Samsung SM-X216B (used for Phase 0 and early Display testing) |
| Development machine | Windows PC with Android Studio (keep project, Gradle home and caches on a drive with enough free space; at least 6–8 GB free was advised) |

Hardware addresses of the test devices are intentionally **not** recorded here, because identification never uses them (FR-C12).

---

## APPENDIX C — DECISION LOG (WHAT WAS CONSIDERED AND REJECTED)

| Decision | Chosen | Rejected and why |
|---|---|---|
| TV identity | Server-issued device id + pairing code | MAC address: hidden/randomized on modern Android, unusable |
| TV login | One-time pairing code | Typing credentials with a remote: poor and less secure |
| TV ↔ server link | WebSocket push | Polling: slower, wasteful; MQTT: later, when scale needs it |
| Timer authority | Server decides, TV enforces locally | Server-only timing: fails when internet drops |
| Architecture | Modular monolith | Microservices: premature complexity |
| Cache/queue | None in v1 | Redis/Kafka: unnecessary for one instance |
| Display UI toolkit | Classic Views | Compose: heavier, awkward for overlay in a service |
| Cross-platform TV framework | Native Kotlin | Heavy runtimes on a 2 GB RAM TV; weaker overlay/kiosk control |
| Console token storage | Memory + HttpOnly refresh cookie | `localStorage`: exposed to script injection |
| Hardware add-ons | None in v1 | Smart plugs/IR blasters: owner wants software-only (kept possible via future Gateway) |

---

## APPENDIX D — GLOSSARY

| Term | Meaning |
|---|---|
| Station | One billable play position (a TV with a PS5), named e.g. "PS5-01" |
| Device | The Tivnox Display installation bound to a station |
| Session | One paid play period on a station |
| Paid time | Time the customer paid for |
| Grace / extra time | Extra minutes allowed after paid time before the hard lock |
| Lock | Black screen and muted sound |
| Tenant | One owner's business and data space |
| Pairing code | 6-digit single-use code linking a TV to an owner |
| Fail-closed | When unsure or disconnected, the TV locks instead of staying open |
| Control level | Full (agent with local timer) or Basic (anything else) |
| RLS | PostgreSQL Row Level Security |
| ADR | Architecture Decision Record in `docs/adr/` |

---

## APPENDIX E — MONOREPO LAYOUT

```
tivnox/
├── contracts/
│   ├── device-protocol/v1/        # JSON Schemas (hello, state, cmd, ack, event …)
│   └── openapi/tivnox-api.yaml
├── tivnox-server/                 # Section 11
├── tivnox-console/                # Section 12
├── tivnox-display/                # Section 13  (Android, package com.tivnox.control)
├── tivnox-simulator/              # Section 14
├── infra/
│   ├── docker-compose.yml
│   └── deploy/
├── docs/
│   ├── architecture.md · protocol.md · assumptions.md · traceability.md
│   ├── tv-compatibility.md        # per-model test results
│   └── adr/                       # one short file per significant decision
└── .github/workflows/
```

---

## 22. v1.1 amendments (owner decisions, 2026-12-18)

This section supersedes earlier sections where they conflict, including **FR-C01** and **Appendix A**. Phase 2 (deployment) is outside this amendment. Requirement IDs below are new. Existing IDs stay in the document; where they conflict, this section wins.

### 22.1 Default station behaviour (supersedes FR-C01)

| ID | Requirement |
|---|---|
| **FR-C17** | A TV is **not locked by default**. The Display app's own duty is to lock automatically when a session's time ends. The admin decides everything else. |

After a session ends, the station still locks (the app's duty). An idle station that the admin has not locked is not required to start locked.

### 22.2 RELEASED

| ID | Requirement |
|---|---|
| **FR-C18** | New station state **RELEASED**: the TV behaves as a normal TV (no overlay, sound on, no timer) but stays connected and shows **Online**. |

### 22.3 Admin actions per station

| ID | Requirement |
|---|---|
| **FR-C19** | Per station the admin can: **Lock now** (works in any state, independent of sessions), **Release**, **Start session** (from LOCKED or RELEASED), **Extend**. |

Lock now still works in any state (FR-C02). Start is allowed from LOCKED or RELEASED.

### 22.4 Boot rule

| ID | Requirement |
|---|---|
| **FR-C20** | On boot the TV resumes the state it had when it went off. The server keeps each station's last commanded state and returns it in `hello_ack`; the TV converges to it. A customer must not escape a lock by power-cycling the TV. |

| Was | After boot |
|---|---|
| RELEASED | RELEASED |
| LOCKED or time over | LOCKED |
| Session running with time left | Resume the session. Time keeps running while the TV is off |
| Session already expired | LOCKED |
| Newly paired | RELEASED |

### 22.5 Local release by remote key

| ID | Requirement |
|---|---|
| **FR-C21** | While the lock overlay is shown, Back pressed 5 times within 5 seconds releases the TV **only** when it has been offline from the server for at least 30 seconds. The release lasts 30 minutes, then the TV locks again if still offline. No on-screen hint. The TV logs it and sends event `local_release` to the server on reconnect. The Console shows it in the audit log. |

### 22.6 Invite-only access

| ID | Requirement |
|---|---|
| **FR-C22** | Access is invite-only. No public signup. Roles: `PLATFORM_ADMIN`, `OWNER`, `STAFF`. |
| **FR-C23** | The platform admin invites owners by email, sets `max_stations` and `valid_until`, can suspend or reactivate, and keeps a manual payment ledger. No payment gateway in v1. `PLATFORM_ADMIN` requires TOTP 2FA. Email goes through an `EmailSender` port with an SMTP adapter. No SMS in v1. |

### 22.7 Plan expiry

| ID | Requirement |
|---|---|
| **FR-C24** | Reminders start 2 days before `valid_until` (banner and email). After `valid_until` there is a grace period (default 3 days, configurable). After grace, new sessions and new pairings are rejected with code `SUBSCRIPTION_INACTIVE`. Running sessions finish. Stations then stay LOCKED. |
