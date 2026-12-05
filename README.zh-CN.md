# Weaver-Girl 插件注册中心

**简体中文** · [English](README.md)

管理 [Weaver-Girl](https://github.com/weaver-girl/weaver-girl) 插件全生命周期的 Web 平台：
身份、版本、来源仓库、契约校验、部署清单与审计。

Weaver-Girl 是钩子底座——插桩引擎本身是产品，插件决定这个引擎成为什么（APM、IAST、RASP、
审计、韧性）。底座自带约 126 个能力 jar，模板仓库演示第三方插件怎么写。缺的是这些插件被
**发布、定版、校验和交付**的地方，也就是本仓库。

> **为什么需要一个 Web 控制台？** 底座明确不长 UI（`docs/positioning.md`：The base should not
> grow a UI）。注册中心不是底座的一部分，而是围绕底座的生态——就像 Maven 仓库不是 `javac`。
> 控制台管理的是插件的*生命周期*，不是 agent 的流量：它不读 span、finding 或指标。理由见
> [`docs/01-why-a-console.zh-CN.md`](docs/01-why-a-console.zh-CN.md)。

## 能力

| 领域 | 做什么 |
| --- | --- |
| **身份** | 每个插件一个稳定的 `plugin.name`（加载器匹配配置、`depends()`、`enabledPlugins` 的键），带类别、负责人、标签与主页 |
| **发布** | 上传 jar → 校验 → 不可变版本。同版本号不同内容被拒绝；撤回的版本从下载路径消失且不可恢复 |
| **元数据** | 读取 `META-INF/weaver-girl-plugin.properties`、`META-INF/weavergirl-capabilities`、ServiceLoader 文件、内嵌 pom 与 class 目标版本，冗余存到版本行上 |
| **校验** | 对齐 agent 加载器规则：契约版本、最小 agent 版本、是否打包了 `weaver-girl-api`/core/slf4j/byte-buddy（破坏 parent-first）、ServiceLoader 声明但不存在的类、自依赖、非法 semver |
| **通道与状态** | `STABLE` / `CANARY` / `LTS`；草稿 → 发布 → 撤回的状态机，配一条只追加的审计记录 |
| **来源** | 一个插件可以维护在多个仓库（主仓库、厂商分支、镜像）。每个版本记录构建自哪个仓库、哪个 ref；GitHub 仓库可同步默认分支、release 与 tag |
| **部署清单** | 按环境固定版本，导出带 sha256、下载地址和传递依赖的 YAML |
| **目录** | 公开、免登录的插件目录（`/api/public/catalog`），固定版本的下载地址 |
| **权限** | 控制台账号（只读 / 维护者 / 管理员）与 CI 令牌（`wgr_<prefix>_<secret>`，只读或可写，明文只显示一次） |
| **审计** | 每次被接受的变更都记录操作者、动作、目标、前后值与 IP |

## 技术栈

- **前端** TypeScript · React 19 · Ant Design 5 · Vite 6 · React Router 7
- **后端** Spring Boot 3.5 · Spring Security · Spring Data JPA · Flyway · Springdoc
- **存储** MySQL 8（元数据与审计）· Redis（令牌使用节流、下载计数）· 本地内容寻址对象存储
  （jar 按 SHA-256 去重）

## 本地运行

依赖：JDK 21、Node 20+、MySQL 8、Redis 6+。Docker Compose 是最短路径：

```bash
docker compose up -d db redis

cd backend && ./mvnw -q -DskipTests package
REGISTRY_ADMIN_PASSWORD=admin123 \
  java -jar backend/target/weaver-girl-registry.jar --server.port=8080
# 控制台：http://localhost:8080/ （构建时把 frontend/dist 打进 jar）

cd frontend && npm ci && npm run dev   # 或者对 jar 跑带热更新的前端
```

`REGISTRY_SEED_SAMPLE_PLUGINS=true` 会把 `~/.m2` 里的内置能力 jar 导入成演示数据，避免新实例空空
如也。全部环境变量见 [`docs/03-running.zh-CN.md`](docs/03-running.zh-CN.md)。

## 从 CI 发布

```bash
curl -f -X POST "$REGISTRY/api/versions" \
  -H "Authorization: Bearer wgr_xxxxxxxx_yyyy..." \
  -F file=@target/weaver-girl-plugin-demo-1.2.0.jar \
  -F publish=true -F channel=STABLE -F releaseNotes="修复 JDBC 钩子"
```

`WARN` 结论需要 `-F allowWarnings=true`；`FAIL` 结论永远不能发布。完整 HTTP 契约见
[`docs/05-api.zh-CN.md`](docs/05-api.zh-CN.md)。

## 仓库结构

```
backend/   Spring Boot 服务：API、校验器、存储、调度
frontend/  React 控制台（由后端 jar 提供，或经 Vite 独立运行）
docs/      定位、架构、运行、发布、API、部署
deploy/    Dockerfile、compose、nginx 示例
scripts/   本地辅助脚本（冒烟测试、演示发布）
```

## 与其它仓库的关系

- [`weaver-girl/weaver-girl`](https://github.com/weaver-girl/weaver-girl) —— 钩子底座本体
- [`weaver-girl/weaver-girl-plugin-template`](https://github.com/weaver-girl/weaver-girl-plugin-template) —— 插件怎么写；校验器实现的就是它的契约规则
- [`weaver-girl/weaver-girl-roundmap`](https://github.com/weaver-girl/weaver-girl-roundmap) —— 本平台所在的路线图（G-104/G-105 目录、F-111/F-112 端点安全、B-115 控制台接入）
- [`weaver-girl/weaver-girl.github.io`](https://github.com/weaver-girl/weaver-girl.github.io) —— 官网

## 许可证

MIT
