# 为什么需要一个控制台

评估的结论是：**需要，但它属于生态，不属于底座。**

## 现状

| 仓库 | 已有的 | 缺的 |
| --- | --- | --- |
| `weaver-girl` | 126 个能力 jar、插件加载器、打包链、文档站、官网 | 插件发布与查询的场所 |
| `weaver-girl-plugin-template` | 第三方插件怎么写，39 个测试，契约规则 | 发布后去哪 |
| `weaver-girl-roundmap` | 路线图：G-104/G-105 插件目录、B-115 控制台接入、F-111/F-112 端点安全 | 实现 |
| `weaver-girl-isolation-goat` | 类隔离对抗测试 | — |

底座 `ROADMAP.md` 的 2.0 节写得很清楚：

> **Management console.** A read-only view of plugins, hooks, health, topology and config, shipped
> separately from the agent. **The base should not grow a UI.**

所以问题不是「底座要不要 UI」，而是「插件生态需不需要一个发布/目录的场所」。答案是需要，理由如下。

## 四个具体缺口

### 1. 插件没有「身份」的权威来源

加载器按 `plugin.name()` 匹配配置、`depends()`、`enabledPlugins`。今天这个键只存在于每个
jar 的 `META-INF/weavergirl-capabilities` 里，散落在 126 个构建产物中。想知道「`jdbc` 这个
能力的负责人是谁、它依赖谁、最新是哪个版本」，只能翻仓库和 release。

### 2. 版本不可变没有被强制

Maven Central 之外，`1.0.0-SNAPSHOT` 可以随时被覆盖。一旦某个 agent 的 `plugins/` 目录里
是覆写过的 `1.0.0`，排障时无法确认实际加载的是哪份字节。加载器自己只能比较版本号，不能比较
内容。

### 3. 契约问题只在运行期、只在日志里暴露

加载器拒绝插件的四种原因（契约更新、agent 太旧、依赖缺失、版本非法）都是运行时 `WARN`，
而且出现一次就被淹没。更隐蔽的是「把 `weaver-girl-api` 打进插件 jar」——它不会报错，只会悄悄
破坏 parent-first 委派，表现为类隔离失效。这两种问题都应该在**发布前**被拦下。

### 4. 部署清单不存在

`java -javaagent:agent.jar=plugins=./plugins` 的 `plugins/` 目录怎么来？今天靠人工拷贝 release
资产。没有「这个环境固定这 12 个 jar、各是哪个版本、校验和是多少」的可复现记录。

## 为什么不做成底座内嵌

三个理由，都在底座文档里：

1. `docs/positioning.md` 把 UI 明确划到产品边界之外（底座只负责插桩、隔离、配置、导出；
   命名、规则、存储、UI 是产品的事）。
2. 控制台需要 MySQL、Redis、账号体系、审计——这些是服务端设施，塞进 agent 会让 agent 变成
   一个有状态的服务器，和「可被任意 attach 的进程内钩子」的定位冲突。
3. 底座已经足够大。让一个 3MB 的 `weaver-girl-api` + agent 组合再拖上一个 Web 应用的依赖树，
   与 1.0 的「轻、稳定、可嵌入」目标相反。

## 边界：它不做什么

| 不做 | 为什么 |
| --- | --- |
| 读 span / finding / 指标 | 那是 APM/IAST 后端的活；注册中心只管「哪个插件、哪个版本、能否入库」 |
| 存储或重建规则包 | `RuleDescriptor`/`Ticket` 属于产品层，路线图 A 工作流 |
| 作为 agent 的远程控制面 | 那是 B 工作流（control plane），协议、灰度、回滚是另一套东西 |
| 代替 Maven Central | 内部发布与公开坐标是两件事；注册中心可以对接 Central 的元数据，但不承担它的角色 |

## 与路线图的对应

- **G-104 插件目录 schema**：本平台的 `plugin` + `plugin_version` + `PluginVerifier` 的 extracted
  字段就是一份可生成、稳定的目录数据模型。
- **G-105 目录 UI/API**：`/api/public/catalog` 与「插件目录」页是它的最小实现，支持按类别、
  框架过滤，给出固定版本的下载地址与校验和。
- **B-115 console 集成**：本平台是 `open-iast-console` 接入控制面之前，插件侧的第一个 console。
- **F-111/F-112 端点安全**：JWT + CI 令牌 + 角色/作用域双控，是端点鉴权的起点；mTLS 与 RBAC
  留给部署层。

## 结论

该做，而且应该独立成仓。它把「插件生态」从一堆散落的 jar 变成一个可查询、可校验、可复现交付
的系统，具体收益：

- 发布时即校验，契约问题在入库前暴露；
- 版本与内容绑定（sha256），排障时能确认加载的是哪份字节；
- 来源仓库与 ref 可追溯；
- 部署清单固定版本，环境之间可复现；
- 目录对外公开，第三方不用读源码就知道有什么、怎么拿。
