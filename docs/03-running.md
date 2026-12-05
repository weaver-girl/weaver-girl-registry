# Running

## Requirements

- JDK 17
- Node 20+ (only to build the frontend)
- MySQL 8 (required)
- Redis 6+ (optional; without it, token throttling and download counters degrade)
- Optional: `GITHUB_TOKEN` (source sync; anonymous works for public repos at a tighter rate limit)

## Shortest path (local)

```bash
# 1) database
mysql -uroot -p -e "
  CREATE DATABASE weaver_registry CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
  CREATE USER 'registry'@'localhost' IDENTIFIED BY 'registry';
  GRANT ALL PRIVILEGES ON weaver_registry.* TO 'registry'@'localhost';"

# 2) build (the console build is embedded in the jar)
cd frontend && npm ci && npm run build && cd ..
cd backend && ./mvnw -q -DskipTests package && cd ..

# 3) run
REGISTRY_ADMIN_PASSWORD=admin123 \
java -jar backend/target/weaver-girl-registry.jar --server.port=8080
```

Open `http://localhost:8080/` and sign in with `admin` / `admin123`.

> If `REGISTRY_ADMIN_PASSWORD` is unset on a fresh database, the first boot prints a random
> password and warns about it. Production must set it explicitly.

## Docker Compose

```bash
docker compose up -d --build
```

`deploy/docker-compose.yml` starts MySQL, Redis and the app; health is `/actuator/health`. Volumes:

- `mysql-data` — metadata and audit;
- `registry-artifacts` — the content-addressed jar store. **Losing it breaks every download**: the
  rows keep the sha256 and path, but the bytes are gone.

## Environment variables

| Variable | Default | Meaning |
| --- | --- | --- |
| `REGISTRY_PORT` | `8080` | HTTP port |
| `REGISTRY_DB_URL` | `jdbc:mysql://localhost:3306/weaver_registry?...` | JDBC URL |
| `REGISTRY_DB_USER` / `REGISTRY_DB_PASSWORD` | `registry` / `registry` | DB account |
| `REGISTRY_REDIS_HOST` / `REGISTRY_REDIS_PORT` | `localhost` / `6379` | Redis |
| `REGISTRY_JWT_SECRET` | empty (random per boot) | 32+ bytes; empty means sessions die on restart |
| `REGISTRY_JWT_TTL` | `12h` | console session lifetime |
| `REGISTRY_STORAGE_ROOT` | `./data/artifacts` | jar store root |
| `REGISTRY_ADMIN_USER` | `admin` | admin created on an empty database |
| `REGISTRY_ADMIN_PASSWORD` | empty (random, printed) | initial admin password |
| `REGISTRY_SUPPORTED_API_VERSION` | `1.0.0` | highest plugin contract accepted |
| `REGISTRY_LATEST_AGENT_VERSION` | `1.0.0` | latest agent, checked against `minimumAgentVersion` |
| `REGISTRY_SEED_CATALOG` | `true` | seed built-in capability identities on first boot |
| `REGISTRY_SEED_SAMPLE_PLUGINS` | `true` | import built-in jars from `~/.m2` as demo data (development) |
| `REGISTRY_CORS_ORIGINS` | local dev origins | comma-separated; production: the console origin only |
| `GITHUB_TOKEN` | empty | source sync; anonymous when empty |
| `REGISTRY_GITHUB_API` | `https://api.github.com` | GitHub Enterprise: `https://<host>/api/v3` |
| `REGISTRY_SCHEDULING` | `true` | reserved |

## Upgrading

1. Back up: `mysqldump weaver_registry` plus the artifacts volume;
2. Swap the jar; Flyway migrates automatically (today only `V1__init.sql`, later versions append);
3. Once health checks pass, retire the old process.

Roll back the jar, not the database. Migrations are meant to be forward-compatible; a destructive
migration must be called out in release notes, and rolling back means restoring the backup.

## Reverse proxy

The console and the API share an origin; forward everything under `/` to the backend
(`deploy/nginx.conf` is the example). If the frontend is deployed separately, add its origin to
`REGISTRY_CORS_ORIGINS` and point the static site at the API (Vite `REGISTRY_API` or nginx
`proxy_pass`).

## Troubleshooting

| Symptom | Cause / fix |
| --- | --- |
| Startup fails with `Schema-validation` | old schema; use `REGISTRY_DDL_AUTO=update` in development, and check Flyway ran in production |
| Login returns 401 | wrong password, disabled account, or `REGISTRY_JWT_SECRET` changed (old tokens die) |
| Upload returns 413 | raise `spring.servlet.multipart.max-file-size` or nginx `client_max_body_size` |
| Download 404 | artifact row exists but the file is gone (volume wiped); confirm the blob before re-verifying |
| Sync reports `NO_TOKEN` | anonymous calls throttled; configure `GITHUB_TOKEN` |
| Every write is 403 while reads work | a read-only CI token; use a writable token or the console account |

## Java target

The project compiles with `maven.compiler.release` from `<java.version>17</java.version>`, so the jar
runs on a JDK 17 runtime. Note that Maven's incremental compiler caches the previous target: after
changing `java.version`, run `./mvnw clean package`, otherwise the jar keeps the older class-file
version (symptom: `UnsupportedClassVersionError` at startup).
