#!/usr/bin/env bash
# End-to-end smoke test against a running registry.
#
#   scripts/smoke.sh http://127.0.0.1:8080 admin admin123 /path/to/plugin.jar
#
# Exits non-zero on the first failed assertion; prints what it proved.
set -euo pipefail

BASE=${1:-http://127.0.0.1:8080}
USER=${2:-admin}
PASS=${3:-admin123}
JAR=${4:-}

say() { printf '\n\033[1m%s\033[0m\n' "$*"; }
ok() { printf '  \033[32m✓\033[0m %s\n' "$*"; }
fail() { printf '  \033[31m✗\033[0m %s\n' "$*"; exit 1; }

say "health"
curl -sf "$BASE/actuator/health" >/dev/null && ok "actuator/health" || fail "health"

say "login"
TOKEN=$(curl -sf -X POST "$BASE/api/auth/login" -H 'Content-Type: application/json' \
  -d "{\"username\":\"$USER\",\"password\":\"$PASS\"}" | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')
[[ -n "$TOKEN" ]] && ok "token issued" || fail "login"

auth=(-H "Authorization: Bearer $TOKEN")

say "dashboard"
curl -sf "$BASE/api/dashboard" "${auth[@]}" | grep -q '"plugins"' && ok "dashboard" || fail "dashboard"

say "public catalog"
curl -sf "$BASE/api/public/catalog?size=1" | grep -q '"items"' && ok "catalog readable without auth" || fail "catalog"

say "authorization"
code=$(curl -s -o /dev/null -w '%{http_code}' "$BASE/api/plugins")
[[ "$code" == "401" ]] && ok "anonymous /api/plugins → 401" || fail "anonymous access returned $code"

if [[ -n "$JAR" ]]; then
  say "verify + publish $JAR"
  REPORT=$(curl -sf -X POST "$BASE/api/verifications" "${auth[@]}" -F "file=@$JAR")
  echo "$REPORT" | grep -q '"verdict"' && ok "verification report" || fail "verification"
  VERSION="9.$(date +%s)"
  code=$(curl -s -o /tmp/smoke-publish.json -w '%{http_code}' -X POST "$BASE/api/versions" "${auth[@]}" \
    -F "file=@$JAR" -F "publish=true" -F "allowWarnings=true" -F "version=$VERSION")
  [[ "$code" == "200" ]] && ok "published $VERSION" || fail "publish returned $code: $(cat /tmp/smoke-publish.json)"

  say "immutability"
  code=$(curl -s -o /dev/null -w '%{http_code}' -X POST "$BASE/api/versions" "${auth[@]}" \
    -F "file=@$JAR" -F "publish=true" -F "allowWarnings=true" -F "version=$VERSION")
  [[ "$code" == "409" ]] && ok "same version rejected → 409" || fail "expected 409, got $code"
fi

say "done"
