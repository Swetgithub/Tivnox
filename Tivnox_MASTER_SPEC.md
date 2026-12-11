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
| Android package | `com.Tivnox.control` |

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
| Tests | JUnit 5, AssertJ, Testcontainers (real PostgreSQL), Spring Modulith test support |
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
- The application connects as role `Tivnox_app`: not the table owner, no `BYPASSRLS`, not superuser.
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

### 8.6 Pairing flow (FR-C09/C10/C11/C12)

1. **First launch (no token):** the app generates `installation_id` (random UUID, stored locally; **not** a hardware identifier) and calls `POST /api/v1/device/pairing/requests` with `installation_id, platform, app_version, capabilities`. Response: `pairing_request_id`, 6-digit `code`, `expires_at`, `poll_secret`.
2. The TV shows the code in large text, with the expiry. If it expires, the app silently requests a new one.
3. The TV polls `GET /api/v1/device/pairing/requests/{id}` every 3 s with header `X-Poll-Secret`. This is the **only** place polling is allowed; it is rate-limited and ends at claim/expiry.
4. **Owner** opens "Add station" in the Console, types the 6 digits and a station name (suggested next free `PS5-NN`; or selects an existing station that has no device, to replace a TV). `POST /api/v1/stations/pair {code, name | station_id}`.
5. Server validates, creates station/device, generates the **device token** (≥ 32 random bytes from a CSPRNG, base64url), stores only its hash, marks the request `CLAIMED`.
6. The next poll returns `CLAIMED` with `device_token`, `device_id`, `station_name` **exactly once**. The app stores the token encrypted via Android Keystore, opens the WebSocket, and enters `LOCKED`. The Console box appears instantly.
7. From then on, reboot or power loss needs nothing: the app auto-starts and reconnects with the token.

Code rules: numeric 6 digits, from `SecureRandom`, unique among active requests, **single use**, TTL 10 min `[ASSUMPTION]`, max 5 wrong attempts per owner account per 10 min, plus per-IP throttling, identical error text for wrong/expired/used codes (no information leak).

**Unlink (Console):** the server revokes the token immediately and sends `UNPAIR` if connected. If the TV is offline, its next connection gets 401, wipes itself and shows a fresh pairing code. The station keeps its name and history.
