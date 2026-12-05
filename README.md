# Weaver-Girl Plugin Registry

[简体中文](README.zh-CN.md) · **English**

The web platform that manages the lifecycle of [Weaver-Girl](https://github.com/weaver-girl/weaver-girl)
plugins: identity, releases, source repositories, contract verification, deployment sets and audit.

Weaver-Girl is a hook base — the interception engine is the product, and a plugin decides what that
engine becomes (APM, IAST, RASP, audit, resilience). The base ships about 126 capability jars and
the template repository shows how to write a third-party one. What was missing was the place where
those plugins are **published, versioned, checked and delivered**. That is this repository.

> **Why a web console at all?** The base explicitly keeps no UI (`docs/positioning.md`: "The base
> should not grow a UI"). A registry is not the base — it is the ecosystem around it, the same way a
> Maven repository is not `javac`. The console manages plugin *lifecycle*, not agent traffic: it does
> not read spans, findings or metrics. See [`docs/01-why-a-console.md`](docs/01-why-a-console.md).

## What it does

| Area | Capability |
| --- | --- |
| **Identity** | One stable `plugin.name` per plugin (the key the loader matches for config, `depends()` and `enabledPlugins`), with category, owner, tags and homepage |
| **Releases** | Upload a jar → verify → immutable version. Same version + different bytes is refused; yanked versions disappear from the download path and cannot be restored |
| **Metadata** | Reads `META-INF/weaver-girl-plugin.properties`, `META-INF/weavergirl-capabilities`, the ServiceLoader file, the embedded pom and the class-file target, and denormalises them onto the version row |
| **Verification** | Mirrors the agent's loader rules: contract version vs platform, minimum agent version, embedded `weaver-girl-api`/core/slf4j/byte-buddy (breaks parent-first delegation), ServiceLoader classes that do not exist, self-dependencies, invalid semver |
| **Channels** | `STABLE` / `CANARY` / `LTS`; draft → publish → yank state machine with an append-only audit trail |
| **Sources** | A plugin can live in several repositories (main, vendor branch, mirror). Each version records the repository and the git ref it was built from; GitHub repos can be synced for default branch, releases and tags |
| **Deployment sets** | Pin versions per environment and export a YAML manifest with checksums, download URLs and the transitive `depends`/`requires` |
| **Catalogue** | Public, unauthenticated plugin directory over `/api/public/catalog`, with stable download URLs |
| **Access** | Console users (viewer / maintainer / admin) and CI tokens (`wgr_<prefix>_<secret>`, read-only or writable, shown once) |
| **Audit** | Every accepted state change records actor, action, target, before/after and IP |

## Stack

- **Frontend** TypeScript · React 19 · Ant Design 5 · Vite 6 · React Router 7
- **Backend** Spring Boot 3.5 · Spring Security · Spring Data JPA · Flyway · Springdoc
- **Storage** MySQL 8 (metadata, audit) · Redis (token use throttling, download counters) · local
  content-addressed blob store (jars, deduplicated by SHA-256)

## Run locally

Prerequisites: JDK 17, Node 20+, MySQL 8, Redis 6+. Docker Compose is the shortest path:

```bash
docker compose up -d db redis          # or point the env vars at your own servers

cd backend && ./mvnw -q -DskipTests package
REGISTRY_ADMIN_PASSWORD=admin123 \
  java -jar backend/target/weaver-girl-registry.jar --server.port=8080
# console at http://localhost:8080/  (the build embeds frontend/dist)

cd frontend && npm ci && npm run dev   # or run the UI with hot reload against the jar
```

`REGISTRY_SEED_SAMPLE_PLUGINS=true` imports the built-in capability jars found in `~/.m2` so a fresh
instance is not empty. See [`docs/03-running.md`](docs/03-running.md) for every variable.

## Publish from CI

```bash
curl -f -X POST "$REGISTRY/api/versions" \
  -H "Authorization: Bearer wgr_xxxxxxxx_yyyy..." \
  -F file=@target/weaver-girl-plugin-demo-1.2.0.jar \
  -F publish=true -F channel=STABLE -F releaseNotes="fixes the JDBC hook"
```

A `WARN` verdict requires `-F allowWarnings=true`; a `FAIL` verdict can never be published. The full
HTTP contract is in [`docs/05-api.md`](docs/05-api.md).

## Repository layout

```
backend/   Spring Boot service: API, verifier, storage, schedulers
frontend/  React console (served by the backend jar, or standalone via Vite)
docs/      positioning, architecture, running, publishing, API, deployment
deploy/    Dockerfile, compose, nginx example
scripts/   local helpers (smoke test, demo publish)
```

## Relationship to the other repositories

- [`weaver-girl/weaver-girl`](https://github.com/weaver-girl/weaver-girl) — the hook base itself
- [`weaver-girl/weaver-girl-plugin-template`](https://github.com/weaver-girl/weaver-girl-plugin-template) — how a plugin is written; the verifier implements its contract rules
- [`weaver-girl/weaver-girl-roundmap`](https://github.com/weaver-girl/weaver-girl-roundmap) — the roadmap this platform is part of (G-104/G-105 catalogue, F-111/F-112 endpoint security, B-115 console integration)
- [`weaver-girl/weaver-girl.github.io`](https://github.com/weaver-girl/weaver-girl.github.io) — the public site

## License

MIT
