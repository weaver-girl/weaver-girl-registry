# HTTP API

Base path `/api`. All responses are JSON. Errors share one shape:

```json
{ "timestamp": "…", "status": 409, "code": "VERIFICATION_FAILED", "message": "…", "fields": { } }
```

Auth: `Authorization: Bearer <jwt>` (console) or `Bearer wgr_<prefix>_<secret>` (CI).
Reads require a session/token; writes require `ROLE_MAINTAINER|ROLE_ADMIN` **and** `SCOPE_write`.

## Auth

| Method | Path | Body | Notes |
| --- | --- | --- | --- |
| POST | `/api/auth/login` | `{username,password}` | → `{token, user}` |
| GET | `/api/auth/me` | — | current profile |
| POST | `/api/auth/password` | `{currentPassword,newPassword}` | |

## Plugins

| Method | Path | Notes |
| --- | --- | --- |
| GET | `/api/plugins?q=&category=&status=&page=&size=` | paged summaries |
| GET | `/api/plugins/{name}` | detail: summary, versions (newest first), sources |
| POST | `/api/plugins` | `{name, artifactName?, displayName?, description?, category?, ownerTeam?, homepage?, tags?}` |
| PATCH | `/api/plugins/{name}` | any of the profile fields; `status` ∈ ACTIVE/DEPRECATED/ARCHIVED |
| DELETE | `/api/plugins/{name}` | only when the plugin has zero versions |

## Versions

| Method | Path | Notes |
| --- | --- | --- |
| GET | `/api/versions?pluginId=&status=&page=&size=` | paged version list |
| GET | `/api/versions/{id}` | one version |
| POST | `/api/versions` (multipart) | publish; fields below |
| POST | `/api/versions/{id}/publish` | DRAFT → PUBLISHED |
| POST | `/api/versions/{id}/yank` | PUBLISHED → YANKED (irreversible) |
| PUT | `/api/versions/{id}` | `{releaseNotes?, channel?, sourceId?, sourceRef?}` |
| POST | `/api/versions/{id}/source?sourceId=&ref=` | attach provenance |
| GET | `/api/versions/{id}/verification` | the stored report |
| GET | `/api/versions/{id}/download` | jar (published only; auth required) |

Publish multipart fields:

| Field | Required | Default | Notes |
| --- | --- | --- | --- |
| `file` | yes | | the plugin jar |
| `pluginName` | | from jar | fallback only |
| `version` | | from jar, then filename | must be semver |
| `channel` | | `STABLE` | STABLE / CANARY / LTS |
| `publish` | | `true` | `false` stores a draft |
| `allowWarnings` | | `false` | accept a WARN verdict |
| `releaseNotes` | | | |
| `sourceId` / `sourceRef` | | | provenance |
| `displayName` / `category` / `ownerTeam` / `homepage` / `tags` | | | applied when the plugin is first created |

## Verification

| Method | Path | Notes |
| --- | --- | --- |
| POST | `/api/verifications` (multipart `file`) | dry run; returns the report |
| POST | `/api/verifications/versions/{id}` | re-run against a stored artifact |
| GET | `/api/verifications/{runId}` | read a saved report |

Report shape:

```json
{
  "runId": 12,
  "sha256": "…",
  "verdict": "WARN",
  "format": "third-party",
  "summary": "通过，但有 2 项警告",
  "checks": [{ "code": "VERSION_MISSING", "severity": "WARN", "title": "…", "detail": "…", "hint": "…" }],
  "extracted": { "pluginName": "demo", "version": "1.0.0", "capabilities": ["demo"], "…": "…" },
  "errorCount": 0
}
```

## Sources

| Method | Path | Notes |
| --- | --- | --- |
| GET | `/api/sources` | |
| POST | `/api/sources` | `{url, pluginId?, provider?, defaultRef?, subdirectory?, note?}` |
| PATCH | `/api/sources/{id}` | link/unlink a plugin, edit ref/note |
| POST | `/api/sources/{id}/sync` | GitHub facts: repo, releases, tags |
| DELETE | `/api/sources/{id}` | |

## Deployment sets

| Method | Path | Notes |
| --- | --- | --- |
| GET | `/api/sets` | |
| POST | `/api/sets` | `{slug, name, description?}` |
| PATCH | `/api/sets/{slug}` | name/description |
| DELETE | `/api/sets/{slug}` | |
| PUT | `/api/sets/{slug}/items` | `{plugin, version, reason?}` — re-pin replaces |
| DELETE | `/api/sets/{slug}/items/{plugin}` | |
| GET | `/api/sets/{slug}/manifest` | resolved manifest (JSON) |
| GET | `/api/sets/{slug}/manifest.yaml` | YAML |

## Public (no auth)

| Method | Path | Notes |
| --- | --- | --- |
| GET | `/api/public/catalog?q=&category=&framework=&page=&size=` | catalogue |
| GET | `/api/public/catalog/plugins/{name}` | one catalogue row + versions |
| GET | `/api/public/plugins/{name}/{version}` | version coordinates |
| GET | `/api/public/plugins/{name}/{version}/download` | jar, no auth, `X-Checksum-Sha256` |

## Governance

| Method | Path | Notes |
| --- | --- | --- |
| GET | `/api/dashboard` | counts, category split, recent releases, stale sources |
| GET | `/api/audit?action=&targetType=&page=&size=` | append-only log |
| GET | `/api/tokens` | caller's tokens |
| POST | `/api/tokens` | `{name, writable, expiresInDays?}` → plaintext shown once |
| DELETE | `/api/tokens/{id}` | revoke |
| GET | `/api/users` | admin only |
| POST | `/api/users` | admin only |
| PATCH | `/api/users/{id}` | admin only: role, enabled, password |

## OpenAPI

Springdoc is mounted at `/swagger-ui.html` and `/v3/api-docs`.
