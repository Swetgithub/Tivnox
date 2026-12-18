#!/bin/sh
# Check a running compose stack. BASE_URL defaults to the Console origin.
set -eu

base=${BASE_URL:-http://localhost}

health=$(curl -fsS "$base/actuator/health")
echo "$health" | grep -q '"status":"UP"'

page=$(curl -fsS "$base/")
echo "$page" | grep -q "Tivnox"

ws_code=$(curl -sS -o /dev/null -w "%{http_code}" \
  -H "Connection: Upgrade" \
  -H "Upgrade: websocket" \
  -H "Sec-WebSocket-Version: 13" \
  -H "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==" \
  "$base/ws/console")
case "$ws_code" in
  401|400|403) ;;
  *)
    echo "Console WebSocket upgrade answered $ws_code" >&2
    exit 1
    ;;
esac

device_code=$(curl -sS -o /dev/null -w "%{http_code}" \
  -H "Connection: Upgrade" \
  -H "Upgrade: websocket" \
  -H "Sec-WebSocket-Version: 13" \
  -H "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==" \
  "$base/ws/device")
case "$device_code" in
  401|400|403) ;;
  *)
    echo "Device WebSocket upgrade answered $device_code" >&2
    exit 1
    ;;
esac

login_code=$(curl -sS -o /tmp/tivnox-login.json -w "%{http_code}" \
  -H "Content-Type: application/json" \
  -H "Origin: $base" \
  -d '{"email":"nobody@example.com","password":"wrong-password-12"}' \
  "$base/api/v1/auth/login")
if [ "$login_code" != "401" ]; then
  echo "Login endpoint answered $login_code" >&2
  exit 1
fi
grep -q "AUTH_FAILED" /tmp/tivnox-login.json

echo "Smoke test passed"
