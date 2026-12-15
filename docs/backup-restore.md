# Backup and restore

Requires `pg_dump` and `psql` on PATH. This script does not start Docker and does not talk to a hosted database unless you set `DB_URL`.

From the repo root, in PowerShell:

```
$env:DB_URL = "postgresql://USER:PASSWORD@HOST:5432/tivnox"
.\scripts\backup.ps1 -OutFile D:\tivnox-backup.sql
```

Restore into an empty database you already created:

```
psql $env:DB_URL -f D:\tivnox-backup.sql
```

The dump is plain SQL. It contains password hashes and encrypted TOTP secrets. Keep it off the repo and off chat. Flyway history is included, so do not restore over a database that already applied a different migration set.

If `pg_dump` is missing, the script exits 1 and nothing was backed up.

On this machine on 2026-12-12, `pg_dump` and `psql` were not on PATH. The script was not run.
