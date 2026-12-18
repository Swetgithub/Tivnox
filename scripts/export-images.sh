#!/bin/sh
# Save the local server and Console images to one tar file.
# Load on the other machine with: docker load -i tivnox-images.tar
set -eu

out=${1:-tivnox-images.tar}
server=${TIVNOX_SERVER_IMAGE:-tivnox-server:local}
console=${TIVNOX_CONSOLE_IMAGE:-tivnox-console:local}

if ! command -v docker >/dev/null 2>&1; then
  echo "docker is not installed. Images were not exported." >&2
  exit 1
fi

docker save -o "$out" "$server" "$console"
echo "Wrote $out"
echo "On the other machine: docker load -i $out"
