# Run Tivnox with Docker

Docker is not installed on the authoring PC. These files were read, and the scripts were checked without starting a container. An image build, `docker compose up`, the Trivy scan, and the smoke test stay unverified until GitHub Actions runs `.github/workflows/docker.yml`.

The stack is PostgreSQL, the server, and the Console. The Console container serves the page and proxies `/api`, `/ws/console`, `/ws/device`, and `/actuator/health` to the server. A TV uses the same public origin as the Console. The Display APK is not inside these images.

## Five steps

1. Install Docker Engine and the Compose plugin on the machine that will run the stack.
2. Copy the repository, or copy only `infra/`, `scripts/`, and the two images.
3. From the repository root, create secrets: `scripts/gen-env.sh` or `scripts/gen-env.ps1`. The script stops if `infra/.env` already exists.
4. Start the stack: `docker compose -f infra/docker-compose.yml --env-file infra/.env up -d --build`.
5. Open `http://localhost`. Set `TIVNOX_SUPERADMIN_EMAIL` and `TIVNOX_SUPERADMIN_PASSWORD` in `infra/.env`, restart the server, then sign in. Turn on TOTP when `TIVNOX_SUPERADMIN_REQUIRE_2FA` is true.

Use `http://localhost`, not a LAN address. The refresh cookie is `Secure`, and browsers accept that cookie on `http://localhost`. A real domain should use the HTTPS profile.

## Ports, volumes, variables

| Item | Value |
|---|---|
| Console | Host port `TIVNOX_CONSOLE_PORT` (default 80) to container 8080 |
| HTTPS profile | Host 80 and 443 on the Caddy container |
| Server | 8080 inside the compose network only |
| PostgreSQL | 5432 inside the compose network only |
| Volume `tivnox_pgdata` | Database files. Survives `docker compose down`. Removed by `down -v` |
| Volumes `tivnox_caddy_data`, `tivnox_caddy_config` | Caddy certificates, only with profile `https` |

Every variable is listed in `infra/.env.example`. Secrets are `POSTGRES_PASSWORD`, `DB_MIGRATION_PASSWORD`, `DB_PASSWORD`, `JWT_SIGNING_KEY`, `TOTP_ENCRYPTION_KEY`, `TIVNOX_SUPERADMIN_PASSWORD`, and `SMTP_PASSWORD` when mail is enabled. `scripts/gen-env.sh` and `scripts/gen-env.ps1` do not invent the platform admin password.

The server image uses the `prod` profile and does not start embedded PostgreSQL. JVM memory comes from `JAVA_TOOL_OPTIONS`. The default HTTP stack sets `TIVNOX_SECURITY_REQUIRE_TLS=false`, because the prod profile otherwise requires HTTPS and the health check is plain HTTP. With the HTTPS profile, set that variable to `true` and set `TIVNOX_CONSOLE_PORT=18080` so Caddy can bind port 80. Point `TIVNOX_DOMAIN` at this machine, and set `CORS_ALLOWED_ORIGINS` and `TIVNOX_CONSOLE_URL` to `https://your-domain`.

```
docker compose -f infra/docker-compose.yml --env-file infra/.env --profile https up -d
```

Leave `TIVNOX_API_BASE` empty. The browser then calls the same origin, and the refresh cookie and CSRF origin check stay on that origin.

## First platform admin

Put the founder email and password in `infra/.env` as `TIVNOX_SUPERADMIN_EMAIL` and `TIVNOX_SUPERADMIN_PASSWORD`. Restart the server container. Every start ensures that platform admin and rotates the stored hash to match the variable. The password must be at least 12 characters and must not be a common password. The log line is `super admin ensured for <email>`. There is no public signup.

If the phone is lost:

```
docker compose -f infra/docker-compose.yml --env-file infra/.env exec server \
  java -jar /app/app.jar \
  --spring.main.web-application-type=none \
  --tivnox.operator.action=reset-2fa \
  --admin-email=admin@example.com
```

The older `create-platform-admin` operator command still works when the environment variables are empty.

## Backup and restore

```
docker compose -f infra/docker-compose.yml --env-file infra/.env exec -T postgres \
  pg_dump -U tivnox_owner -d tivnox -Fc > tivnox.dump

docker compose -f infra/docker-compose.yml --env-file infra/.env exec -T postgres \
  pg_restore -U tivnox_owner -d tivnox --clean --if-exists < tivnox.dump
```

On Windows PowerShell, `pg_dump` redirection can corrupt a custom-format file. Prefer the `.sh` form in Git Bash, or write the dump inside the container and `docker compose cp` it out. A restore replaces objects in the current database. Stop the server first if the parlor is in use. This restore was not run here.

## Update and rollback

Build or pull the new images, then:

```
docker compose -f infra/docker-compose.yml --env-file infra/.env up -d
```

The server runs Flyway on startup. Migrations move forward only. Rolling the image back does not undo a migration. Roll back only to an image that still understands the schema already applied. Keep the previous image tag and a dump from before the update.

## Move to another machine

1. On the old machine, take a `pg_dump` as above.
2. Export images: `scripts/export-images.sh` or `scripts/export-images.ps1`.
3. Copy `tivnox-images.tar`, `tivnox.dump`, `infra/`, and `infra/.env` by a private channel. `.env` holds the secrets.
4. On the new machine: `docker load -i tivnox-images.tar`.
5. Start only PostgreSQL, restore the dump, then start the full stack.

`init.sql` runs only when `tivnox_pgdata` is empty. A restored database already has the roles. The passwords in `.env` must match the passwords stored in that database.

## What the images do not contain

- Application source code
- Documentation
- The Android signing keystore
- The Display APK

The APK is a separate download from the Display workflow artifact `tivnox-display-staging`.
