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

The `dev` profile runs an idempotent seed. It refuses to run when `prod` is also active. Local seed emails are `admin@tivnox.local` and `owner@demo.tivnox.local`. The seed passwords live in `DevSeed` on this machine. They are not repeated here.

On every start, in every profile, set both `TIVNOX_SUPERADMIN_EMAIL` and `TIVNOX_SUPERADMIN_PASSWORD` to keep one platform admin in sync with those variables. Changing the password variable and restarting rotates the stored hash. The password must meet the normal policy. The server never logs the password. In `dev`, if both variables are empty, the seed above still runs. In `prod`, empty variables create nothing and the server logs one warning.

`TIVNOX_SUPERADMIN_REQUIRE_2FA` defaults to false in `dev` and true in `prod`. When it is true, platform pages need TOTP.

If the authenticator phone is lost:

```
.\gradlew.bat bootRun --args="--tivnox.operator.action=reset-2fa --admin-email=admin@example.com"
```

Create a platform admin by operator command only when the environment variables are not used:

```
.\gradlew.bat bootRun --args="--tivnox.operator.action=create-platform-admin --admin-email=admin@example.com --admin-password=replace-with-12-chars"
```

Sign in with email and password. If the server asks for a code, enter the 6-digit authenticator code on the second step.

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
