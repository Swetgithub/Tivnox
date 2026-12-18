# Setup on a new PC

Tivnox runs locally without Docker. JDK 21 is required. Node.js is required for the Console and the simulator.

## 1. Clone and folders

Use a disk with a few gigabytes free. This machine keeps caches off `C:`:

- `GRADLE_USER_HOME=D:\gradle`
- `npm_config_cache=D:\npm-cache`
- `PLAYWRIGHT_BROWSERS_PATH=D:\playwright-browsers`

## 2. Server

From `tivnox-server`:

```
$env:GRADLE_USER_HOME='D:\gradle'
$env:SPRING_PROFILES_ACTIVE='dev'
$env:TIVNOX_POSTGRES_EMBEDDED='true'
.\gradlew.bat bootRun
```

Embedded PostgreSQL stores data in `TIVNOX_DATA_DIR`, or `.tivnox-data` when that variable is empty. The directory is git-ignored. Accounts survive a restart.

The `dev` profile runs an idempotent seed. It refuses to run when `prod` is also active.

| Role | Email | Password | TOTP secret |
|---|---|---|---|
| Platform admin | `admin@tivnox.local` | `Platform-Admin-12` | `JBSWY3DPEHPK3PXP` |
| Demo owner | `owner@demo.tivnox.local` | `Demo-Owner-12` | optional |

Create the first platform admin in any profile, including a later production host, with:

```
.\gradlew.bat bootRun --args="--tivnox.operator.action=create-platform-admin --admin-email=admin@example.com --admin-password=replace-with-12-chars"
```

That command is idempotent for the same email. The admin must turn on TOTP after the first login.

Mail: leave `SMTP_HOST` empty to write invite and reset links to the server log. Set `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD`, `SMTP_FROM`, and `SMTP_STARTTLS` for real mail. Console links use `TIVNOX_CONSOLE_URL` (default `http://localhost:5173`). Plan grace is `TIVNOX_EXPIRY_GRACE_DAYS` (default 3).

## 3. Console

From `tivnox-console`:

```
$env:npm_config_cache='D:\npm-cache'
npm install
npx vite --host localhost --port 5173
```

Open `http://localhost:5173`. The browser origin must be that host so the refresh cookie matches.

## 4. Tests

Server: `.\gradlew.bat test` from `tivnox-server`.

Console: `npm test` and `npm run e2e` from `tivnox-console`. Playwright starts the server and Console when they are not already running.

Simulator: `node --experimental-strip-types simulator.ts --scenario hold` from `tivnox-simulator`.

Real TVs are not part of this setup. See `docs/tv-install.md`.
