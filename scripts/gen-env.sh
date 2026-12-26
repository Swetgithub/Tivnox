#!/bin/sh
# Write infra/.env with random secrets. Refuse to overwrite an existing file.
set -eu

root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
target="$root/infra/.env"
example="$root/infra/.env.example"

if [ -e "$target" ]; then
  echo "infra/.env already exists. It was not changed." >&2
  exit 1
fi

secret() {
  if command -v openssl >/dev/null 2>&1; then
    openssl rand -hex 32
  else
    od -An -N32 -tx1 /dev/urandom | tr -d ' \n'
  fi
}

postgres=$(secret)
owner=$(secret)
app=$(secret)
jwt=$(secret)
totp=$(secret)

umask 077
sed \
  -e "s/^POSTGRES_PASSWORD=.*/POSTGRES_PASSWORD=$postgres/" \
  -e "s/^DB_MIGRATION_PASSWORD=.*/DB_MIGRATION_PASSWORD=$owner/" \
  -e "s/^DB_PASSWORD=.*/DB_PASSWORD=$app/" \
  -e "s/^JWT_SIGNING_KEY=.*/JWT_SIGNING_KEY=$jwt/" \
  -e "s/^TOTP_ENCRYPTION_KEY=.*/TOTP_ENCRYPTION_KEY=$totp/" \
  "$example" > "$target"

echo "Wrote infra/.env"
echo "Set TIVNOX_SUPERADMIN_EMAIL and TIVNOX_SUPERADMIN_PASSWORD in infra/.env before the first prod start."
echo "This script does not invent a platform admin password."
