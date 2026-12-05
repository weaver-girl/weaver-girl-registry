# 架构

```
┌──────────────────────────── 浏览器 ────────────────────────────┐
│  React 19 + TypeScript + Ant Design 5  (frontend/)             │
└───────────────┬────────────────────────────────────────────────┘
                │ fetch /api/**  (Bearer: JWT 或 wgr_ CI 令牌)
┌───────────────▼────────────────────────────────────────────────┐
│  Spring Boot 3.5  (backend/)                                    │
│                                                                 │
│  SecurityConfig ─ BearerAuthFilter ─┬─ JwtService (控制台)       │
│                                     └─ TokenAuthService (CI)    │
│                                                                 │
│  PluginController  VersionController  SourceController          │
│  PluginSetController  VerificationController  Catalog  Audit    │
│                                                                 │
│  VersionService ─▶ PluginVerifier ─▶ PluginJarReader            │
│        │                     │          (META-INF / class 版本)  │
│        ├─▶ ArtifactStorage (sha256 内容寻址)                     │
│        └─▶ VerificationRun (报告持久化)                          │
│                                                                 │
│  DashboardController       GitHubClient (source sync)           │
└───────────────┬───────────────────────────┬─────────────────────┘
                │ JPA / Flyway              │ Redis
        ┌───────▼────────┐          ┌───────▼────────┐
        │ MySQL 8        │          │ Redis           │
        │ 元数据 + 审计   │          │ 令牌节流/下载计数│
        └────────────────┘          └────────────────┘
```

## 领域模型

```
plugin           1 ──── * plugin_version * ──── 1 artifact        (sha256 去重)
  │                          │
  │                          ├── verification_run                 (校验报告)
  │                          └── plugin_source (可选)             (仓库 + ref)
  │
  └── * plugin_source      (一个插件可来自多个仓库)

plugin_set       1 ──── * plugin_set_item      (插件名 + 固定版本)
app_user         1 ──── * api_token            (CI 令牌，哈希存储)
audit_log                                     (只追加)
```

关键决定：

- **`plugin` 与 `plugin_version` 分开。** 身份稳定（加载器按键匹配），版本不可变。删除插件时若有
  版本会被拒绝，只能归档。
- **`artifact` 独立于版本。** 同一份 jar（sha256 相同）被两个插件/版本引用时只存一份；下载计数也
  按 artifact 记。
- **校验报告独立存表。** 版本指向生成它的 `verification_run`；「重新校验」生成新报告，不覆盖旧结论，
  这样能回答「当时是凭什么放它进来的」。
- **来源是实体不是字段。** 路线图里明确一个插件可能维护在多个仓库；版本记录 `source_id` + `ref`。

## 发布管线

```
上传 jar
  │
  ├─ 1. ArtifactStorage 先把字节落临时文件并算 sha256（不占内存）
  ├─ 2. PluginVerifier 读 jar，产出 Check 列表 + extracted 元数据
  │     FAIL → 409，报告一并返回，不入库
  │     WARN 且未 allowWarnings → 409，报告一并返回
  ├─ 3. 解析 plugin.name / version（jar 优先，请求参数兜底），校验 semver
  ├─ 4. 冲突检查：同版本号已存在 → 409（同内容或无内容都拒）
  ├─ 5. 存储 artifact（按 sha256 去重）、持久化 verification_run
  ├─ 6. 写 plugin_version（DRAFT 或 PUBLISHED），审计留痕
  └─ 7. 返回版本 + 插件 + 校验报告
```

## 校验器

`PluginVerifier` 的每条检查都对应加载器的一条规则，或者一条「不报错但破坏隔离」的既定契约：

| 检查 | 严重级别 | 对应加载器/契约 |
| --- | --- | --- |
| 契约文件是否存在 | ERROR | `PluginJarScanner` 只认识带标记的 jar |
| `plugin.apiVersion > ` 平台支持 | ERROR | `PluginCompatibilityChecker` check 1 |
| `minimumAgentVersion > ` 最新 agent | ERROR | check 2 |
| 打包了 api/core/slf4j/byte-buddy | ERROR | 模板契约：parent-first 委派 |
| ServiceLoader 类不存在 | ERROR | `ServiceLoader` 加载失败 |
| 依赖自身 | ERROR | check 4 |
| 版本号非法 | ERROR | check 5 |
| 缺 `plugin.version` / `apiVersion` | WARN | 内置 jar 的实际形态 |
| 有服务类无 capability 清单 | WARN | 加载器退化为文件名推断 |
| 缺 Maven 元数据 | INFO | — |
| class 文件目标 JDK | INFO | — |

## 认证与授权

两条通道，一个过滤器：

- **控制台**：`POST /api/auth/login` → JWT（`role` claim）。JWT 总带 `SCOPE_write`。
- **CI 令牌**：`Authorization: Bearer wgr_<prefix>_<secret>`。只存 secret 的 SHA-256；`prefix`
  用于定位行。令牌带 `read` 或 `read,write`。

写操作要求 **角色（MAINTAINER/ADMIN）且有 `SCOPE_write`**；所以只读令牌能看到一切但改不了任何东西。

## 存储

- **MySQL**：全部元数据，Flyway 管理 schema（`backend/src/main/resources/db/migration`）。
- **Redis**（可选降级）：
  - `registry:token:lastused:<id>` —— 令牌最近使用时间每分钟最多写一次库；
  - `registry:downloads:<artifactId>` —— 下载计数聚合后再落库。
  Redis 不可用时两者都静默降级，不影响读与下载。
- **本地磁盘**：`<root>/ab/cd/<sha256>/<filename>`，SHA-256 即身份。

## 前端

- 路由懒加载（`lazy()`），首屏只加载工作台；
- 登录态存 `localStorage`（`wgr.token`），401 时自动登出；
- Ant Design 主题 token 与 weaver-girl 各站点一致：纸色底、近黑字、赭石色作为唯一信号色；
- 生产环境由后端 jar 提供（`WebConfig` 的 SPA fallback），开发环境由 Vite 代理 `/api`。
