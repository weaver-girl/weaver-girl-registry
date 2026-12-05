# Deployment

## Artefact

One self-contained Spring Boot jar: `backend/target/weaver-girl-registry.jar` (~75 MB, console build
and all dependencies included). Needs a JDK 17 runtime.

## Docker

```bash
# from the repository root
docker build -f deploy/Dockerfile -t weaver-girl-registry:0.1.0 .
```

The image is based on `eclipse-temurin:21-jre`, runs as a non-root user, and keeps data under `/data`
(`REGISTRY_STORAGE_ROOT=/data/artifacts`).

## Compose

```bash
cd deploy && docker compose up -d
```

`deploy/docker-compose.yml` contains:

- `db`: MySQL 8, volume `mysql-data`;
- `redis`: Redis 7, internal only;
- `app`: the application on `8080`, volume `registry-artifacts`, health check `/actuator/health`;
- optional `nginx`: the example reverse proxy.

Required variables:

```yaml
REGISTRY_DB_URL: jdbc:mysql://db:3306/weaver_registry?useUnicode=true&characterEncoding=utf8&allowPublicKeyRetrieval=true&useSSL=false
REGISTRY_DB_USER: registry
REGISTRY_DB_PASSWORD: <strong password>
REGISTRY_REDIS_HOST: redis
REGISTRY_JWT_SECRET: <32+ bytes>
REGISTRY_ADMIN_PASSWORD: <initial admin password>
```

## Production checklist

- [ ] `REGISTRY_JWT_SECRET` is set and is not a repository default;
- [ ] `REGISTRY_ADMIN_PASSWORD` is set and changed after the first login;
- [ ] MySQL and Redis are reachable only from the internal network; the app is the only entry;
- [ ] the artifacts volume is backed up and capacity-monitored (each jar is stored once — dedup keeps
      growth slow);
- [ ] nginx `client_max_body_size` is at least `spring.servlet.multipart.max-file-size`;
- [ ] the console origin is the only entry in `REGISTRY_CORS_ORIGINS`;
- [ ] `GITHUB_TOKEN` is a read-only PAT with least privilege (`repo` only for private repositories);
- [ ] decide whether `/api/public/**` may be internet-facing; for an internal platform, block it at
      the proxy;
- [ ] a restore drill has run: restore `mysqldump` plus the artifacts volume, then download a version
      and check the sha256.

## Multiple instances

This version assumes local SQL and local storage, so it is **single-instance** (a content-addressed
directory cannot be shared across machines without a shared filesystem). To scale out:

1. Replace `ArtifactStorage` with an S3/OSS implementation (the interface is only `store` / `load` /
   `quarantine` / `path`);
2. No session work is needed (stateless JWTs);
3. Redis token throttling already fits multiple instances.

## Upgrading and rollback

See [`03-running.md`](03-running.md#upgrading).
