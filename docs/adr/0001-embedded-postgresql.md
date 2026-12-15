# ADR 0001 — Embedded PostgreSQL for local tests

Section A-21 requires one pluggable provider: Testcontainers when Docker exists, embedded PostgreSQL otherwise. This machine has no Docker. The library is not named in the spec, so it is recorded here.

Choice: `io.zonky.test:embedded-postgres` 2.2.3 (Maven Central, 2026-11-21). It starts a real PostgreSQL process and exposes a JDBC URL. The bundled binaries are PostgreSQL 14.25. Production compose pins `postgres:17` until a newer major image tag is verified. Both paths run the same Flyway migrations and the same tests, including RLS.

`TODO(VERIFY):` Zonky 2.2.3 ships PostgreSQL 14.25, not the latest major. Confirm RLS behaviour used here matches PostgreSQL 17 before production.
