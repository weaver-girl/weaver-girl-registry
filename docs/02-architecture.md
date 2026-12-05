# Architecture

```
┌──────────────────────────── browser ───────────────────────────┐
│  React 19 + TypeScript + Ant Design 5  (frontend/)             │
└───────────────┬────────────────────────────────────────────────┘
                │ fetch /api/**  (Bearer: JWT or wgr_ CI token)
┌───────────────▼────────────────────────────────────────────────┐
│  Spring Boot 3.5  (backend/)                                   │
│                                                                 │
│  SecurityConfig ─ BearerAuthFilter ─┬─ JwtService (console)     │
│                                     └─ TokenAuthService (CI)    │
│                                                                 │
│  PluginController  VersionController  SourceController          │
│  PluginSetController  VerificationController  Catalog  Audit    │
│                                                                 │
│  VersionService ─▶ PluginVerifier ─▶ PluginJarReader            │
│        │                     │        (META-INF / class version)│
│        ├─▶ ArtifactStorage (sha256 content addressing)          │
│        └─▶ VerificationRun (persisted report)                   │
│                                                                 │
│  DashboardController       GitHubClient (source sync)           │
└───────────────┬───────────────────────────┬─────────────────────┘
                │ JPA / Flyway              │ Redis
        ┌───────▼────────┐          ┌───────▼────────┐
        │ MySQL 8        │          │ Redis           │
        │ metadata+audit │          │ token/counters  │
        └────────────────┘          └────────────────┘
```

## Domain model

```
plugin           1 ──── * plugin_version * ──── 1 artifact        (deduped by sha256)
  │                          │
  │                          ├── verification_run                 (report)
  │                          └── plugin_source (optional)          (repo + ref)
  │
  └── * plugin_source      (one plugin may live in several repositories)

plugin_set       1 ──── * plugin_set_item      (plugin name + pinned version)
app_user         1 ──── * api_token            (CI tokens, hashed)
audit_log                                     (append-only)
```

Decisions worth stating:

- **`plugin` and `plugin_version` are separate.** Identity is stable (the loader matches on it);
  versions are immutable. Deleting a plugin with versions is refused; archive it instead.
- **`artifact` is independent of version.** The same jar (same sha256) referenced by two
  plugins/versions is stored once; download counters are per artifact.
- **Verification reports are their own table.** A version points at the run that admitted it;
  re-verifying creates a new report instead of overwriting the old verdict, so "what let this in at
  the time" stays answerable.
- **A source is an entity, not a field.** The roadmap states a plugin may live in several repos; each
  version records `source_id` + `ref`.

## Publish pipeline

```
upload jar
  │
  ├─ 1. ArtifactStorage streams the bytes to a temp file and hashes (no large buffers)
  ├─ 2. PluginVerifier reads the jar, produces Checks + extracted metadata
  │     FAIL → 409, report returned, nothing stored
  │     WARN without allowWarnings → 409, report returned
  ├─ 3. resolve plugin.name / version (jar first, request params as fallback), validate semver
  ├─ 4. conflict check: version exists → 409 (identical or not)
  ├─ 5. store artifact (dedupe by sha256), persist verification_run
  ├─ 6. write plugin_version (DRAFT or PUBLISHED), record audit
  └─ 7. return version + plugin + report
```

## The verifier

Each check mirrors a loader rule or a stated contract that fails silently:

| Check | Severity | Loader / contract |
| --- | --- | --- |
| Contract files present | ERROR | `PluginJarScanner` only recognises marked jars |
| `plugin.apiVersion >` supported | ERROR | `PluginCompatibilityChecker` check 1 |
| `minimumAgentVersion >` latest agent | ERROR | check 2 |
| Bundled api/core/slf4j/byte-buddy | ERROR | template contract: parent-first delegation |
| ServiceLoader class missing | ERROR | `ServiceLoader` failure |
| Depends on itself | ERROR | check 4 |
| Invalid version | ERROR | check 5 |
| Missing `plugin.version` / `apiVersion` | WARN | what the built-in jars actually ship |
| Services without capability list | WARN | loader falls back to the file name |
| No Maven metadata | INFO | — |
| Class-file target JDK | INFO | — |

## Authentication and authorisation

Two channels, one filter:

- **Console**: `POST /api/auth/login` → JWT with a `role` claim. A JWT always carries `SCOPE_write`.
- **CI token**: `Authorization: Bearer wgr_<prefix>_<secret>`. Only the SHA-256 of the secret is
  stored; `prefix` locates the row. A token carries `read` or `read,write`.

Writes require **the role (MAINTAINER/ADMIN) and `SCOPE_write`**, so a read-only token sees
everything and changes nothing.

## Storage

- **MySQL**: all metadata; Flyway owns the schema (`backend/src/main/resources/db/migration`).
- **Redis** (degrades silently):
  - `registry:token:lastused:<id>` — at most one DB write per token per minute;
  - `registry:downloads:<artifactId>` — download counters aggregated before persisting.
- **Local disk**: `<root>/ab/cd/<sha256>/<filename>`; the hash is the identity.

## Frontend

- Routes are lazy-loaded; the first paint only loads the dashboard;
- The session lives in `localStorage` (`wgr.token`); a 401 logs out;
- Ant Design tokens match the other Weaver-Girl sites: paper ground, near-black ink, ochre as the
  single signal colour;
- Production: served by the backend jar (`WebConfig` SPA fallback). Development: Vite proxies `/api`.
