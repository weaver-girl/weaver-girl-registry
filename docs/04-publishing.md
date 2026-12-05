# Publishing

## From the console

1. **Verify** (optional but recommended): upload on the Verify page, read the report; nothing is
   stored.
2. **Publish**: upload → "verify this jar" → plugin name/version are prefilled from the jar → pick a
   channel, write release notes → submit.
3. A `WARN` verdict requires "allow warnings"; `FAIL` can never be submitted.

## From CI

```bash
#!/usr/bin/env bash
set -euo pipefail

PLUGIN_VERSION=$(mvn -q help:evaluate -Dexpression=project.version -DforceStdout)
mvn -q -DskipTests package

curl -f -X POST "$REGISTRY_URL/api/versions" \
  -H "Authorization: Bearer $REGISTRY_TOKEN" \
  -F "file=@target/weaver-girl-plugin-${PLUGIN_NAME}-${PLUGIN_VERSION}.jar" \
  -F "publish=true" \
  -F "channel=STABLE" \
  -F "releaseNotes=release ${PLUGIN_VERSION}" \
  -F "allowWarnings=false"
```

- Create the token on the Tokens page; it is shown once. A read-only token is enough for a
  verification step; use a writable one only for the publish step.
- Plugin name and version come from `META-INF/weaver-girl-plugin.properties`. When the jar omits
  them, pass `-F pluginName=... -F version=...`.
- A `FAIL` returns `409` with the full report:

```json
{
  "status": 409,
  "code": "VERIFICATION_FAILED",
  "message": "2 项错误，插件不能入库",
  "verification": { "verdict": "FAIL", "checks": [ ... ] }
}
```

## Version rules

| Case | Behaviour |
| --- | --- |
| Same version, same bytes | `409`: already published |
| Same version, different bytes | `409`: published versions are immutable; bump the version |
| Restore a yanked version | Not allowed; publish a new version |
| Yank the last published version | The blob is quarantined (`.yanked` suffix) off the download path |
| `FAIL` verdict | Never publishable |
| `WARN` verdict | Requires explicit `allowWarnings` (console checkbox / CI flag) |

## Where metadata comes from

The verifier reads the jar and the result is denormalised onto the version row:

- `plugin.name` / `plugin.version` / `plugin.apiVersion` / `plugin.minimumAgentVersion` — properties;
- `depends` / `requires` / `exports` / `targetFrameworks` — properties;
- `capabilities` — `META-INF/weavergirl-capabilities`, one `name()` per line;
- ServiceLoader classes — `META-INF/services/...WeaverPlugin`;
- `buildTool` — whether the embedded pom uses maven-compiler-plugin / kotlin-maven-plugin;
- `javaTarget` — class-file major version (52 → Java 8, 61 → 17, 65 → 21).

## Channels

- `STABLE`: the default, regular releases;
- `CANARY`: previews for a few environments first;
- `LTS`: long-term support, usually paired with a long-lived set baseline.

A channel is a version attribute. It does not change loader behaviour or the download path; it gives
consumers a reason to pick one version over another.

## Source references

A publish may carry `sourceId` (registered on the Sources page) and `sourceRef` (tag / commit /
branch) so the version detail can answer "which repository, which commit built this".

## Yanking

Yank is irreversible on purpose: the version disappears from downloads and manifest resolution, and
the row stays as history (`YANKED`). It is for "this version should not exist", not for "this
version has a bug" — a bug fix is a new version. Yanking breaks every manifest pinned to it.

## Deployment sets

1. Create a set on the Sets page (e.g. `prod-web`);
2. Pin plugin versions (published only);
3. Export `manifest.yaml`:

```yaml
slug: "prod-web"
name: "Production web cluster"
plugins:
  - name: "servlet"
    version: "1.0.0"
    file: "weaver-girl-plugin-servlet-1.0.0.jar"
    sha256: "ce46245f…"
    url: "/api/public/plugins/servlet/1.0.0/download"
```

Resolution expands `depends` / `requires`: a dependency pinned in the set resolves to that pin;
an unpinned one resolves to the newest published version. Truly missing dependencies are listed
under `unresolved`.
