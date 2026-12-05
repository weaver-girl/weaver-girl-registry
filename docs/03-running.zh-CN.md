# 运行

## 依赖

- JDK 17
- Node 20+（只在构建前端时需要）
- MySQL 8（必须）
- Redis 6+（可选；不可用时令牌节流与下载计数降级为直写/跳过）
- 可选：`GITHUB_TOKEN`（来源仓库同步；公开仓库匿名也能用，只是限流更紧）

## 最短路径（本机）

```bash
# 1) 数据库
mysql -uroot -p -e "
  CREATE DATABASE weaver_registry CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
  CREATE USER 'registry'@'localhost' IDENTIFIED BY 'registry';
  GRANT ALL PRIVILEGES ON weaver_registry.* TO 'registry'@'localhost';"

# 2) 构建（前端构建产物会打进 jar）
cd frontend && npm ci && npm run build && cd ..
cd backend && ./mvnw -q -DskipTests package && cd ..

# 3) 启动
REGISTRY_ADMIN_PASSWORD=admin123 \
REGISTRY_JWT_SECRET='至少 32 字节的随机串，dev 可省略' \
java -jar backend/target/weaver-girl-registry.jar --server.port=8080
```

打开 `http://localhost:8080/`，用 `admin` / `admin123` 登录。

> 第一次启动如果没设 `REGISTRY_ADMIN_PASSWORD`，会在日志里打印一个随机密码并明确警告。生产必须显式设置。

## Docker Compose

```bash
docker compose up -d --build
```

`deploy/docker-compose.yml` 起 MySQL、Redis 和应用；应用的健康检查走 `/actuator/health`。数据卷：

- `mysql-data` —— 元数据与审计；
- `registry-artifacts` —— 内容寻址的 jar 存储，**这个卷不能丢**，否则下载地址全部失效（元数据里有
  sha256 和路径，但字节没了）。

## 环境变量

| 变量 | 默认 | 说明 |
| --- | --- | --- |
| `REGISTRY_PORT` | `8080` | HTTP 端口 |
| `REGISTRY_DB_URL` | `jdbc:mysql://localhost:3306/weaver_registry?...` | JDBC URL |
| `REGISTRY_DB_USER` / `REGISTRY_DB_PASSWORD` | `registry` / `registry` | 数据库账号 |
| `REGISTRY_REDIS_HOST` / `REGISTRY_REDIS_PORT` | `localhost` / `6379` | Redis |
| `REGISTRY_JWT_SECRET` | 空（每次启动随机） | 至少 32 字节；空则重启后会话失效 |
| `REGISTRY_JWT_TTL` | `12h` | 控制台会话时长 |
| `REGISTRY_STORAGE_ROOT` | `./data/artifacts` | jar 存储根目录 |
| `REGISTRY_ADMIN_USER` | `admin` | 空库时创建的管理员用户名 |
| `REGISTRY_ADMIN_PASSWORD` | 空（随机并打印） | 管理员初始密码 |
| `REGISTRY_SUPPORTED_API_VERSION` | `1.0.0` | 平台支持的插件契约上限 |
| `REGISTRY_LATEST_AGENT_VERSION` | `1.0.0` | 已发布的最新 agent，用于 `minimumAgentVersion` 检查 |
| `REGISTRY_SEED_CATALOG` | `true` | 初始化时写入内置能力插件身份 |
| `REGISTRY_SEED_SAMPLE_PLUGINS` | `true` | 从 `~/.m2` 导入内置 jar 作演示数据（只用于开发） |
| `REGISTRY_CORS_ORIGINS` | 本地开发地址 | 逗号分隔；生产只填控制台域名 |
| `GITHUB_TOKEN` | 空 | 来源仓库同步；空则匿名（限流更紧） |
| `REGISTRY_GITHUB_API` | `https://api.github.com` | 企业 GitHub 时改成 `https://<host>/api/v3` |
| `REGISTRY_SCHEDULING` | `true` | 预留：定时刷新 |

## 升级

1. 备份：`mysqldump weaver_registry` + 拷贝 artifacts 卷；
2. 换新 jar 启动，Flyway 自动迁移（当前只有 `V1__init.sql`，后续按顺序追加）；
3. 健康检查通过后，旧进程退出。

回滚只回滚 jar，不要回滚数据库——Flyway 迁移通常是向前兼容的；如果新版本带了破坏性迁移，在
发布说明里写清楚，回滚时用备份恢复。

## 反向代理

控制台与 API 同源，nginx 把 `/` 全部转发到后端即可（`deploy/nginx.conf` 是一份示例）。如果前端
单独部署在另一个域名，把该域名加进 `REGISTRY_CORS_ORIGINS`，并把 API 前缀配到静态站点侧（Vite
`REGISTRY_API` 或 nginx 的 `proxy_pass`）。

## 排障

| 现象 | 原因 / 处理 |
| --- | --- |
| 启动报 `Schema-validation` | 用了旧的表结构；开发时 `REGISTRY_DDL_AUTO=update`，生产检查 Flyway 是否跑过 |
| 登录 401 | 密码错、账号被禁用，或 `REGISTRY_JWT_SECRET` 变了（重启后旧 token 失效） |
| 上传 413 | `spring.servlet.multipart.max-file-size` 太小，改配置或 nginx `client_max_body_size` |
| 下载 404 | artifact 行在但卷上文件缺失（卷被清过）；用版本详情里的「重新校验」前先确认文件还在 |
| 同步报 `NO_TOKEN` | 匿名请求被限流；配置 `GITHUB_TOKEN` |
| 所有写操作 403，读正常 | 用的是只读 CI 令牌；换可写令牌或用账号登录 |

## Java 目标版本

项目用 `<java.version>17</java.version>` 决定编译目标，jar 可以在 JDK 17 运行时上跑。注意 Maven
增量编译会缓存上一次的 target：改完 `java.version` 要 `./mvnw clean package`，否则 jar 里仍是旧
的 class 版本（现象是启动报 `UnsupportedClassVersionError`）。
