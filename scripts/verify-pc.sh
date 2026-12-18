#!/usr/bin/env bash
set -u
fail=0
echo "== Tools =="
git --version
java -version 2>&1 | head -1
node -v
java -version 2>&1 | grep -q '"21' || { echo "WARNING: JDK 21 needed"; fail=1; }
node -v | grep -q '^v22' || echo "WARNING: Node 22 recommended"
echo "== Free disk on this drive =="
df -h . | tail -1
echo "== Server tests =="
(cd tivnox-server && ./gradlew test) || fail=1
echo "== Console tests =="
(cd tivnox-console && (npm ci || npm install) && npm test) || fail=1
echo "== Result =="
if [ $fail -eq 0 ]; then echo "ALL OK"; else echo "SOMETHING FAILED (see above)"; fi
exit $fail
