# Why a console

The assessment: **yes, it is needed — as part of the ecosystem, not of the base.**

## Where things stand

| Repository | Has | Missing |
| --- | --- | --- |
| `weaver-girl` | 126 capability jars, plugin loader, packaging, docs site, website | a place to publish and query plugins |
| `weaver-girl-plugin-template` | how a third-party plugin is written, 39 tests, the contract rules | where it goes after publishing |
| `weaver-girl-roundmap` | roadmap: G-104/G-105 catalogue, B-115 console integration, F-111/F-112 endpoint security | the implementation |
| `weaver-girl-isolation-goat` | adversarial class-loader tests | — |

The base's own `ROADMAP.md`, section 2.0, is explicit:

> **Management console.** A read-only view of plugins, hooks, health, topology and config, shipped
> separately from the agent. **The base should not grow a UI.**

So the question is not "should the base have a UI" but "does the plugin ecosystem need a place to
publish and catalogue plugins". It does.

## Four concrete gaps

### 1. No authoritative source of plugin identity

The loader matches configuration, `depends()` and `enabledPlugins` on `plugin.name()`. Today that key
lives only inside each jar's `META-INF/weavergirl-capabilities`, scattered across 126 build outputs.
Answering "who owns `jdbc`, what does it depend on, what is the latest version" means trawling
repositories and releases.

### 2. Version immutability is not enforced

Outside Maven Central, `1.0.0-SNAPSHOT` can be overwritten at will. When an agent's `plugins/`
directory holds an overwritten `1.0.0`, troubleshooting cannot confirm which bytes were loaded. The
loader can compare version numbers, not content.

### 3. Contract problems surface only at runtime, only in logs

The loader's four rejection reasons (newer contract, agent too old, missing dependency, invalid
version) are runtime `WARN`s, drowned after one occurrence. The subtler one — packaging
`weaver-girl-api` into the plugin jar — does not error at all; it silently breaks parent-first
delegation and shows up as broken class isolation. Both belong before the publish, not after the
deploy.

### 4. No deployment manifest

Where does the `plugins/` directory for `java -javaagent:agent.jar=plugins=./plugins` come from?
Today: copying release assets by hand. There is no reproducible record of "this environment pins
these 12 jars, at these versions, with these checksums".

## Why not inside the base

1. `docs/positioning.md` draws the line: the base owns interception, isolation, configuration and
   export; naming, rules, storage and UI belong to the product.
2. The console needs MySQL, Redis, accounts and audit — server infrastructure. Embedding it in the
   agent would make the agent a stateful server, contradicting its role as an attachable in-process
   hook layer.
3. The base is already large. Adding a full web application's dependency tree to the
   3 MB `api` + agent combination runs against 1.0's "small, stable, embeddable" goal.

## Boundaries: what it does not do

| Not | Why |
| --- | --- |
| Read spans, findings or metrics | That is an APM/IAST backend; the registry only answers "which plugin, which version, admissible?" |
| Store or rebuild rule packs | `RuleDescriptor` and products belong to workstream A |
| Act as the agent control plane | That is workstream B; protocol, canary and rollback are a different system |
| Replace Maven Central | Internal publication and public coordinates are different jobs; the registry may read Central metadata but does not fill its role |

## Mapping to the roadmap

- **G-104 catalogue schema**: `plugin` + `plugin_version` + the verifier's extracted fields are a
  stable, generatable catalogue data model.
- **G-105 catalogue UI/API**: `/api/public/catalog` and the catalogue page are a minimal
  implementation, filterable by category and framework, with pinned download URLs and checksums.
- **B-115 console integration**: this is the first plugin-side console before `open-iast-console`
  joins the control plane.
- **F-111/F-112 endpoint security**: JWT + CI tokens + role/scope dual control is the starting
  point; mTLS and RBAC are left to the deployment layer.

## Conclusion

Build it, as its own repository. It turns "the plugin ecosystem" from a pile of jars into a system
that can be queried, verified and delivered reproducibly: verification at publish time, content
bound to a version by sha256, traceable source repository and ref, reproducible per-environment
manifests, and a public catalogue third parties can read without reading the source.
