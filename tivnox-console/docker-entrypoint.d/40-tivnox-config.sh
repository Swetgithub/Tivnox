#!/bin/sh
set -eu

base="${TIVNOX_API_BASE:-}"
case "$base" in
  *\"*|*\'*|*\\*)
    echo "TIVNOX_API_BASE contains an unsafe character" >&2
    exit 1
    ;;
esac

printf 'window.__TIVNOX_API_BASE__ = "%s";\n' "$base" > /usr/share/nginx/html/config.js
