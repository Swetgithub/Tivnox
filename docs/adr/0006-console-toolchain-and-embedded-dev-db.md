# ADR 0006 — Console toolchain pins and local embedded PostgreSQL

The Console uses only the libraries named in Section 5.2. Two pins need a written reason.

TypeScript latest on npm at build time is 7.0.2. `typescript-eslint` 8.75.0 declares `typescript >=4.8.4 <6.1.0`, so the Console pins TypeScript 6.0.3, the newest release that ESLint can load. `TODO(VERIFY):` move to TypeScript 7 when typescript-eslint accepts it.

`@types/node` 26.6.12 is a dev-only type package. The storage test reads source files with `node:fs`, and Playwright's config is Node. It is not a runtime dependency of the Console.

jsdom 31.2.0 pulls `undici` 8, which requires Node `>=22.19.0`. This machine is Node 22.14.0, so the Console pins jsdom 27.4.0 (the newest 27.x release checked, and it does not depend on that undici). `TODO(VERIFY):` move back to the latest jsdom when Node is 22.19 or newer.

Local Playwright needs a dev server and PostgreSQL. Docker is not installed (ADR 0001). `tivnox.postgres.embedded=true` starts the same Zonky embedded PostgreSQL already used by tests, creates `tivnox_app`, and points Flyway at the `postgres` superuser. It does nothing unless that flag is set. Production keeps `DB_URL`.
