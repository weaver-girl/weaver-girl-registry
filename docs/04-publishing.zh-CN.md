# 发布流程

## 从控制台

1. **校验 jar**（可选但推荐）：「校验 jar」页上传，看报告，不写入任何版本；
2. **发布版本**：上传 jar → 点「校验这个 jar」→ 插件名/版本从 jar 自动填好 → 选通道、写发布说明 →
   提交；
3. 如果结论是 `WARN`，勾选「允许带警告发布」才能提交；`FAIL` 永远提交不了。

## 从 CI

```bash
#!/usr/bin/env bash
set -euo pipefail

PLUGIN_VERSION=$(mvn -q help:evaluate -Dexpression=project.version -DforceStdout)
mvn -q -DskipTests package

curl -f -X POST "$REGISTRY_URL/api/versions" \
  -H "Authorization: Bearer $REGISTRY_TOKEN" \
  -F "file=@target/weaver-girl-plugin-${PLUGIN_NAME}-${PLUGIN_VERSION}.jar" \
  -F "publish=true" \
  -F "channel=STABLE" \
  -F "releaseNotes=release ${PLUGIN_VERSION}" \
  -F "allowWarnings=false"
```

- 令牌在控制台「令牌与成员」创建，只显示一次；建议只读版本用于校验步骤，可写版本放在发布步骤。
- 插件名与版本从 jar 的 `META-INF/weaver-girl-plugin.properties` 读取；jar 没写时可以用
  `-F pluginName=... -F version=...` 兜底。
- `FAIL` 返回 `409`，响应体里带完整校验报告：

```json
{
  "status": 409,
  "code": "VERIFICATION_FAILED",
  "message": "2 项错误，插件不能入库",
  "verification": { "verdict": "FAIL", "checks": [ ... ] }
}
```

## 版本规则

| 场景 | 行为 |
| --- | --- |
| 同版本号、同内容 | `409`：已发布过 |
| 同版本号、不同内容 | `409`：已发布版本不可覆盖，请提升版本号 |
| 撤回后想恢复 | 不允许；发新版本 |
| 撤回最后一个已发布版本 | 制品文件从下载路径隔离（`.yanked` 后缀） |
| `FAIL` 校验 | 永远不能发布 |
| `WARN` 校验 | 需要显式 `allowWarnings`（控制台勾选 / CI 传参） |

## 元数据从哪来

发布时校验器读 jar 并落库：

- `plugin.name` / `plugin.version` / `plugin.apiVersion` / `plugin.minimumAgentVersion` —— properties 文件；
- `depends` / `requires` / `exports` / `targetFrameworks` —— properties 文件；
- `capabilities` —— `META-INF/weavergirl-capabilities`，每个 `name()` 一行；
- ServiceLoader 类列表 —— `META-INF/services/...WeaverPlugin`；
- `buildTool` —— 内嵌 pom 是否用 maven-compiler-plugin / kotlin-maven-plugin；
- `javaTarget` —— class 文件主版本号（52 → Java 8，61 → 17，65 → 21）。

## 渠道

- `STABLE`：默认，常规发布；
- `CANARY`：预览版，给少数环境先试；
- `LTS`：长期支持，通常配合插件集的长期基线。

通道是版本属性，不影响加载器行为，也不影响下载——它只是给使用方一个选择依据。

## 来源引用

发布时可以附上 `sourceId`（在「来源仓库」页登记过）与 `sourceRef`（tag / commit / 分支）。
之后可以在版本详情里追到「这一版是从哪个仓库、哪个提交构建的」。

## 撤回

撤回（yank）是不可逆的产品决定：版本从下载与清单解析里消失，历史记录保留（状态变为 `YANKED`）。
它只用于「这个版本不该存在」的情况；发现 bug 时**发新版本**才是常规做法——撤回会让所有钉在这
一版上的清单立刻解析失败。

## 部署清单

1. 「部署清单」页新建一个 set（如 `prod-web`）；
2. 把插件版本固定进去（只能固定已发布版本）；
3. 导出 `manifest.yaml`：

```yaml
slug: "prod-web"
name: "生产 Web 集群"
plugins:
  - name: "servlet"
    version: "1.0.0"
    file: "weaver-girl-plugin-servlet-1.0.0.jar"
    sha256: "ce46245f…"
    url: "/api/public/plugins/servlet/1.0.0/download"
```

清单解析会展开 `depends` / `requires`：清单里固定了的依赖按清单版本解析，没固定的取最新的已发布版本
（并在 `unresolved` 里列出真正找不到的依赖）。
