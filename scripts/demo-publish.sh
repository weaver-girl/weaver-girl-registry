#!/usr/bin/env bash
# Publishes a local built-in plugin jar and pins it into a demo set, so every screen has content.
#
#   scripts/demo-publish.sh http://127.0.0.1:8080 admin admin123
set -euo pipefail

BASE=${1:-http://127.0.0.1:8080}
USER=${2:-admin}
PASS=${3:-admin123}
M2=${M2:-$HOME/.m2/repository/io/github/cc11001100}

TOKEN=$(curl -sf -X POST "$BASE/api/auth/login" -H 'Content-Type: application/json' \
  -d "{\"username\":\"$USER\",\"password\":\"$PASS\"}" | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')
auth=(-H "Authorization: Bearer $TOKEN")

ADR=$(curl -s -X POST "$BASE/api/sets" "${auth[@]}" -H 'Content-Type: application/json' \
  -d '{"slug":"demo","name":"演示清单","description":"由 scripts/demo-publish.sh 创建"}' || true)

for capability in jdbc servlet springmvc redis; do
  jar=$(ls "$M2/weaver-girl-plugin-$capability"/*/*.jar 2>/dev/null | grep -v sources | grep -v javadoc | head -1 || true)
  [[ -n "$jar" ]] || { echo "skip $capability (no local jar)"; continue; }
  version=$(basename "$(dirname "$jar")")
  echo "publish $capability:$version"
  curl -sf -X POST "$BASE/api/versions" "${auth[@]}" \
    -F "file=@$jar" -F "publish=true" -F "allowWarnings=true" \
    -F "pluginName=$capability" -F "version=$version" >/dev/null || echo "  (already present)"
  curl -sf -X PUT "$BASE/api/sets/demo/items" "${auth[@]}" -H 'Content-Type: application/json' \
    -d "{\"plugin\":\"$capability\",\"version\":\"$version\"}" >/dev/null
done

echo "manifest: $BASE/api/sets/demo/manifest.yaml"
