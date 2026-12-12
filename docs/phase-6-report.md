# Phase 6 report (2026-12-12)

## Done

Tivnox Console in `tivnox-console/`. Login, master grid, station detail, add-station pairing, staff, audit, account, and parlor settings. Access token is a module variable. Refresh uses the `tivnox_refresh` HttpOnly cookie and `X-Tivnox-Request: 1`. Live updates use `POST /api/v1/realtime/tickets` then `/ws/console`. Action buttons wait for `command.result`. Strings are in `src/lib/strings.ts`.

API shapes follow `contracts/openapi/tivnox-v1.yaml` plus the JSON fields the server already returns (`StationService.view`, `SessionService.OpenSession.asMap`, auth and ticket controllers). There is no `docs/console-prototype.jsx`.

`docs/adr/0006-console-toolchain-and-embedded-dev-db.md` records the TypeScript 6.0.3 pin, `@types/node`, jsdom 27.4.0, and the dev-only embedded PostgreSQL flag.

The dev JWT placeholder in `application.yml` was 31 bytes and failed `AccessTokens`'s 32-byte check. It is now 32 bytes. The check is unchanged.

## Tests

- `npx tsc --noEmit` in `tivnox-console`: exit 0.
- `npx eslint src e2e`: exit 0.
- `npx vitest run`: 4 files, 6 tests passed.
- Playwright `e2e/happy-path.spec.ts`: 1 passed (7.9s) against the dev server with `TIVNOX_POSTGRES_EMBEDDED=true` and simulator `--scenario hold`. Path: login, pair by code, start, extend, lock.
- Server `gradlew test` after the embedded-Postgres hook: see the command output for this step. Baseline before the hook: 25 passed, 0 failed.

## Skipped

Automated WCAG scanner. Two-factor UI is a notice until Phase 7 adds the routes (they are not in the OpenAPI file). Audit filters apply to the loaded page; `AuditController` has no filter query parameters. `station.removed` is handled if a `station_id` field arrives; the server does not emit that event today.

## Assumptions

A-05, A-09, A-10, A-11, A-15, A-16, A-20. TypeScript 6.0.3 and jsdom 27.4.0 because newer releases need a newer Node than 22.14.0.

## TODO(VERIFY)

- JavaScript gzip of the main chunk `dist/assets/index-*.js` measured at 185,727 bytes (about 181 KB), under the 200 KB assumption. The build also warns that the raw chunk is over 500 KB before gzip.
- Move to TypeScript 7 and jsdom 31 when Node is new enough for their peers.
- Real browser installability of the PWA on a phone.

## How to run

From `tivnox-console`, with `npm_config_cache=D:\npm-cache` and `PLAYWRIGHT_BROWSERS_PATH=D:\playwright-browsers`:

`npm test`

`npm run dev` (proxies `/api` and `/ws` to `http://127.0.0.1:8080`)

Server, from `tivnox-server`:

`SPRING_PROFILES_ACTIVE=dev` and `TIVNOX_POSTGRES_EMBEDDED=true`, then `gradlew bootRun` with operator args `--tivnox.operator.action=create-tenant`.

## Known issues

Console e2e was not repeated on a freshly killed JVM after the passing run. The dev server used for that run was still the process started for this step. A second pairing on the same database named the next `PS5-NN`.
