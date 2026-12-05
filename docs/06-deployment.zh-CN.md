# 部署

## 产物

一个自包含的 Spring Boot jar：`backend/target/weaver-girl-registry.jar`（约 75 MB，含前端构建与
全部依赖）。要求 JDK 17 运行时。

## Docker

```bash
# 在仓库根目录
docker build -f deploy/Dockerfile -t weaver-girl-registry:0.1.0 .
```

镜像基于 `eclipse-temurin:21-jre`，非 root 用户运行，数据目录 `/data`（`REGISTRY_STORAGE_ROOT=/data/artifacts`）。

## Compose

```bash
cd deploy && docker compose up -d
```

`deploy/docker-compose.yml` 包含：

- `db`：MySQL 8，数据卷 `mysql-data`；
- `redis`：Redis 7，仅内网；
- `app`：应用，映射 `8080`，数据卷 `registry-artifacts`，健康检查 `/actuator/health`；
- 可选 `nginx`：示例反代配置。

必需的环境变量：

```yaml
REGISTRY_DB_URL: jdbc:mysql://db:3306/weaver_registry?useUnicode=true&characterEncoding=utf8&allowPublicKeyRetrieval=true&useSSL=false
REGISTRY_DB_USER: registry
REGISTRY_DB_PASSWORD: <强密码>
REGISTRY_REDIS_HOST: redis
REGISTRY_JWT_SECRET: <至少 32 字节>
REGISTRY_ADMIN_PASSWORD: <首次启动的管理员密码>
```

## 生产检查清单

- [ ] `REGISTRY_JWT_SECRET` 已设置且不是仓库里的默认值；
- [ ] `REGISTRY_ADMIN_PASSWORD` 已设置，并在首次登录后修改；
- [ ] MySQL 与 Redis 只在内网可达；应用是唯一入口；
- [ ] artifacts 卷有备份与容量告警（每份 jar 只存一次，去重后增长很慢）；
- [ ] nginx `client_max_body_size` 不小于 `spring.servlet.multipart.max-file-size`；
- [ ] 控制台域名写进 `REGISTRY_CORS_ORIGINS`，其它来源不开放；
- [ ] `GITHUB_TOKEN` 使用只读、最小权限的 PAT（`repo` 只在需要私有仓库时给）；
- [ ] 公开目录 `/api/public/**` 是否要被公网访问——如果只做内部平台，在反代上屏蔽该前缀；
- [ ] 备份恢复演练过：`mysqldump` + artifacts 卷一起恢复后，任一版本可下载且 sha256 一致。

## 多实例

当前版本假设 SQL 与对象存储是本地的，**只能单实例**（内容寻址目录不能共享给多台机器而不挂共享
文件系统）。需要横向扩展时：

1. 把 `ArtifactStorage` 换成 S3/OSS 实现（接口只有 `store` / `load` / `quarantine` / `path`）；
2. 会话无需改造（无状态 JWT）；
3. Redis 的令牌节流天然支持多实例。

## 升级与回滚

见 [`03-running.zh-CN.md`](03-running.zh-CN.md#升级)。
