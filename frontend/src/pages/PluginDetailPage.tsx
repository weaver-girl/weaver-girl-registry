import { useCallback, useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { Alert, App, Button, Descriptions, Form, Input, Modal, Select, Skeleton, Table, Tabs } from "antd";
import { api } from "../api/client";
import type { PluginDetail, PluginVersionView, PluginSet, VerificationView, SourceView } from "../api/types";
import { PageHeader, CopyField } from "../components/PageHeader";
import { StatusTag } from "../components/StatusTags";
import { ConfirmModal, VersionDetailDrawer } from "../components/VerificationPanel";
import { bytes, relativeTime, shortHash } from "../lib/format";
import { errorMessage, useAuth } from "../lib/auth";

export default function PluginDetailPage() {
  const { name = "" } = useParams();
  const { canWrite } = useAuth();
  const { message, modal } = App.useApp();
  const [detail, setDetail] = useState<PluginDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [active, setActive] = useState<PluginVersionView | null>(null);
  const [activeChecks, setActiveChecks] = useState<VerificationView | null>(null);
  const [loadingChecks, setLoadingChecks] = useState(false);
  const [confirmYank, setConfirmYank] = useState<PluginVersionView | null>(null);
  const [editOpen, setEditOpen] = useState(false);
  const [sets, setSets] = useState<PluginSet[]>([]);
  const [sources, setSources] = useState<SourceView[]>([]);

  const load = useCallback(async () => {
    try {
      const result = await api.get<PluginDetail>(`/api/plugins/${name}`);
      setDetail(result);
      setError(null);
    } catch (e) {
      setError(errorMessage(e));
    }
  }, [name]);

  useEffect(() => {
    void load();
    api.get<PluginSet[]>("/api/sets").then(setSets).catch(() => undefined);
    api.get<SourceView[]>("/api/sources").then(setSources).catch(() => undefined);
  }, [load]);

  const openVersion = async (version: PluginVersionView) => {
    setActive(version);
    setActiveChecks(null);
    setLoadingChecks(true);
    try {
      const checks = await api.get<VerificationView>(`/api/versions/${version.id}/verification`);
      setActiveChecks(checks);
    } catch {
      setActiveChecks(null);
    } finally {
      setLoadingChecks(false);
    }
  };

  if (error) return <Alert type="error" message="加载失败" description={error} showIcon />;
  if (!detail) return <Skeleton active paragraph={{ rows: 10 }} />;

  const { plugin, versions } = detail;

  const yank = async () => {
    if (!confirmYank) return;
    try {
      await api.post(`/api/versions/${confirmYank.id}/yank`);
      message.success("已撤回该版本");
      setConfirmYank(null);
      setActive(null);
      await load();
    } catch (e) {
      message.error(errorMessage(e));
    }
  };

  const publishVersion = async () => {
    if (!active) return;
    try {
      await api.post(`/api/versions/${active.id}/publish`);
      message.success("已发布");
      setActive(null);
      await load();
    } catch (e) {
      message.error(errorMessage(e));
    }
  };

  const recheck = async () => {
    if (!active) return;
    setLoadingChecks(true);
    try {
      const result = await api.post<VerificationView>(`/api/verifications/versions/${active.id}`);
      const refreshed = await api.get<PluginVersionView>(`/api/versions/${active.id}`);
      setActive(refreshed);
      setActiveChecks(result);
      message.success(`校验完成：${result.verdict}`);
      await load();
    } catch (e) {
      message.error(errorMessage(e));
    } finally {
      setLoadingChecks(false);
    }
  };

  const addToSet = (set: PluginSet) => {
    const published = versions.filter((v) => v.status === "PUBLISHED");
    const latest = published[0];
    if (!latest) {
      message.warning("该插件还没有已发布版本");
      return;
    }
    modal.confirm({
      title: `把 ${plugin.name} 固定进「${set.name}」`,
      content: (
        <div>
          <p className="muted" style={{ marginTop: 0 }}>
            部署清单固定版本而不是跟随最新；重复加入会用新版本替换旧的固定。
          </p>
          <Select
            defaultValue={latest.version}
            id="set-version"
            style={{ width: "100%" }}
            options={published.map((v) => ({ label: `${v.version}（${relativeTime(v.publishedAt)}发布）`, value: v.version }))}
          />
        </div>
      ),
      okText: "加入",
      onOk: async () => {
        const select = document.getElementById("set-version") as HTMLInputElement | null;
        const version = select?.value || latest.version;
        try {
          await api.put(`/api/sets/${set.slug}/items`, { plugin: plugin.name, version });
          message.success("已加入部署清单");
        } catch (e) {
          message.error(errorMessage(e));
        }
      },
    });
  };

  return (
    <>
      <PageHeader
        eyebrow="Plugin"
        title={plugin.displayName}
        description={plugin.description || "暂无描述。发布 jar 时会自动创建身份，管理员可以在这里补充描述、类别与负责人。"}
        actions={
          <>
            <Link to="/plugins">
              <Button>返回列表</Button>
            </Link>
            {canWrite ? (
              <Button onClick={() => setEditOpen(true)}>编辑档案</Button>
            ) : null}
            {canWrite && sets.length ? (
              <Select
                placeholder="加入部署清单"
                style={{ width: 170 }}
                value={null}
                options={sets.map((set) => ({ label: set.name, value: set.slug }))}
                onChange={(slug) => {
                  const set = sets.find((s) => s.slug === slug);
                  if (set) addToSet(set);
                }}
              />
            ) : null}
          </>
        }
      />

      <div className="stat-grid">
        <div className="stat">
          <div className="stat-label">插件名</div>
          <div className="stat-value mono" style={{ fontSize: 17 }}>
            {plugin.name}
          </div>
          <div className="stat-hint mono">{plugin.artifactName}</div>
        </div>
        <div className="stat">
          <div className="stat-label">最新版本</div>
          <div className="stat-value" style={{ fontSize: 20 }}>
            {plugin.latestVersion ?? "—"}
          </div>
          <div className="stat-hint">
            <StatusTag value={plugin.latestStatus} /> <StatusTag value={plugin.latestVerification} />
          </div>
        </div>
        <div className="stat">
          <div className="stat-label">版本</div>
          <div className="stat-value">{plugin.versionCount}</div>
          <div className="stat-hint">{plugin.publishedCount} 个已发布</div>
        </div>
        <div className="stat">
          <div className="stat-label">类别</div>
          <div className="stat-value" style={{ fontSize: 18 }}>
            {plugin.categoryLabel}
          </div>
          <div className="stat-hint">{plugin.ownerTeam ?? "未指定负责人"}</div>
        </div>
      </div>

      <div className="card" style={{ marginBottom: 16 }}>
        <Tabs
          items={[
            {
              key: "versions",
              label: `版本 ${versions.length}`,
              children: (
                <Table<PluginVersionView>
                  rowKey="id"
                  size="small"
                  dataSource={versions}
                  pagination={false}
                  onRow={(record) => ({ onClick: () => void openVersion(record), style: { cursor: "pointer" } })}
                  columns={[
                    {
                      title: "版本",
                      dataIndex: "version",
                      render: (value: string) => <span className="version-pill">{value}</span>,
                    },
                    { title: "状态", dataIndex: "status", width: 90, render: (v: string) => <StatusTag value={v} /> },
                    {
                      title: "校验",
                      dataIndex: "verification",
                      width: 90,
                      render: (v: string) => <StatusTag value={v} />,
                    },
                    {
                      title: "契约",
                      dataIndex: "apiVersion",
                      width: 110,
                      render: (v?: string) => <span className="mono">{v ?? "—"}</span>,
                    },
                    {
                      title: "大小",
                      dataIndex: "sizeBytes",
                      width: 90,
                      render: (v: number) => <span className="muted">{bytes(v)}</span>,
                    },
                    {
                      title: "SHA-256",
                      dataIndex: "checksumSha256",
                      render: (v?: string) => (
                        <span className="mono faint" title={v}>
                          {shortHash(v)}
                        </span>
                      ),
                    },
                    {
                      title: "时间",
                      dataIndex: "publishedAt",
                      width: 120,
                      render: (v: string | undefined, row) => (
                        <span className="muted">{relativeTime(v ?? row.createdAt)}</span>
                      ),
                    },
                    {
                      title: "",
                      width: 70,
                      render: (_: unknown, row) => (
                        <Button size="small" type="link" onClick={(event) => { event.stopPropagation(); void openVersion(row); }}>
                          详情
                        </Button>
                      ),
                    },
                  ]}
                />
              ),
            },
            {
              key: "sources",
              label: `来源仓库 ${plugin.id ? sources.filter((s) => s.pluginId === plugin.id).length : 0}`,
              children: (
                <div>
                  {sources.filter((s) => s.pluginId === plugin.id).length === 0 ? (
                    <p className="muted">
                      还没有登记来源仓库。<Link to="/sources">在来源仓库页面登记</Link>，发布时可以引用某个 commit 或 tag。
                    </p>
                  ) : (
                    sources
                      .filter((s) => s.pluginId === plugin.id)
                      .map((source) => (
                        <div key={source.id} style={{ padding: "10px 0", borderBottom: "1px solid var(--line)" }}>
                          <a href={source.url} target="_blank" rel="noreferrer" className="mono">
                            {source.url}
                          </a>
                          <div className="faint" style={{ fontSize: 12, marginTop: 3 }}>
                            {source.provider} · ref {source.defaultRef ?? "—"} · 上次同步{" "}
                            {source.lastSyncedAt ? relativeTime(source.lastSyncedAt) : "从未"}
                          </div>
                        </div>
                      ))
                  )}
                </div>
              ),
            },
            {
              key: "usage",
              label: "接入方式",
              children: <UsageTab detail={detail} />,
            },
          ]}
        />
      </div>

      <VersionDetailDrawer
        version={active}
        pluginName={plugin.name}
        open={Boolean(active)}
        onClose={() => setActive(null)}
        onPublish={publishVersion}
        onYank={() => setConfirmYank(active)}
        onRecheck={recheck}
        canWrite={canWrite}
        checks={
          activeChecks
            ? {
                verdict: activeChecks.verdict,
                summary: activeChecks.summary,
                format: activeChecks.format,
                checks: activeChecks.checks,
                extracted: activeChecks.extracted,
              }
            : null
        }
        loadingChecks={loadingChecks}
      />

      <ConfirmModal
        open={Boolean(confirmYank)}
        title="撤回版本"
        danger
        okText="撤回"
        onCancel={() => setConfirmYank(null)}
        onOk={yank}
        content={
          <div>
            <p>
              撤回后 <span className="mono">{confirmYank?.version}</span> 立即从下载路径消失，且不能恢复。
            </p>
            <p className="muted" style={{ marginBottom: 0 }}>
              如果只是发现内容有问题，正确做法是发一个新的补丁版本；撤回只用于把不该存在的版本从分发里拿掉。
            </p>
          </div>
        }
      />

      <EditPluginModal
        open={editOpen}
        plugin={plugin}
        onClose={() => setEditOpen(false)}
        onSaved={() => {
          setEditOpen(false);
          void load();
        }}
      />
    </>
  );
}

function UsageTab({ detail }: { detail: PluginDetail }) {
  const latest = detail.versions.find((v) => v.status === "PUBLISHED");
  return (
    <div>
      <p className="muted" style={{ marginTop: 0 }}>
        把 jar 放进 agent 的 <span className="code-inline">plugins/</span> 目录，或用下面的坐标从注册表下载。
        版本固定到具体号，不要在部署里引用最新。
      </p>
      <div className="code-band">
        {`# 下载（sha256 校验）\ncurl -fLO ${locationOrigin()}/api/public/plugins/${detail.plugin.name}/${
          latest?.version ?? "<version>"
        }/download\nsha256sum ${latest?.artifactFilename ?? "<file>.jar"}\n\n# 启动 agent\njava -javaagent:weaver-girl-agent.jar=plugins=./plugins \\\n     -jar app.jar`}
      </div>
      <div style={{ marginTop: 16 }}>
        <CopyField label="插件名（enabledPlugins / 配置键）" value={detail.plugin.name} />
        <CopyField
          label="最新发布下载地址"
          value={latest ? `/api/public/plugins/${detail.plugin.name}/${latest.version}/download` : undefined}
        />
        <CopyField label="SHA-256" value={latest?.checksumSha256} />
      </div>
      <Descriptions size="small" column={2} style={{ marginTop: 12 }}>
        <Descriptions.Item label="depends">
          {latest?.depends.length ? latest.depends.join(", ") : "—"}
        </Descriptions.Item>
        <Descriptions.Item label="requires">
          {latest?.requires.length ? latest.requires.join(", ") : "—"}
        </Descriptions.Item>
      </Descriptions>
    </div>
  );
}

function locationOrigin() {
  return window.location.origin;
}

function EditPluginModal({
  open,
  plugin,
  onClose,
  onSaved,
}: {
  open: boolean;
  plugin: PluginDetail["plugin"];
  onClose: () => void;
  onSaved: () => void;
}) {
  const { message } = App.useApp();
  const [form] = Form.useForm();
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (open) {
      form.setFieldsValue({
        displayName: plugin.displayName,
        description: plugin.description,
        category: plugin.category,
        ownerTeam: plugin.ownerTeam,
        homepage: plugin.homepage,
        tags: plugin.tags.join(","),
        status: plugin.status,
        artifactName: plugin.artifactName,
      });
    }
  }, [open, form, plugin]);

  const save = async () => {
    const values = await form.validateFields();
    setSaving(true);
    try {
      await api.patch(`/api/plugins/${plugin.name}`, { ...values, tags: values.tags });
      message.success("已保存");
      onSaved();
    } catch (e) {
      message.error(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal open={open} title="编辑插件档案" onCancel={onClose} onOk={save} confirmLoading={saving} width={560}>
      <Form form={form} layout="vertical" requiredMark={false}>
        <Form.Item name="displayName" label="显示名" rules={[{ required: true }]}>
          <Input />
        </Form.Item>
        <Form.Item name="description" label="描述">
          <Input.TextArea rows={3} />
        </Form.Item>
        <Form.Item name="category" label="类别">
          <Select
            options={[
              { label: "插桩", value: "INSTRUMENTATION" },
              { label: "Web/服务端", value: "WEB" },
              { label: "RPC", value: "RPC" },
              { label: "数据库/ORM", value: "DATABASE" },
              { label: "缓存", value: "CACHE" },
              { label: "消息队列", value: "MESSAGING" },
              { label: "可观测", value: "OBSERVABILITY" },
              { label: "运行时能力", value: "RUNTIME" },
              { label: "安全", value: "SECURITY" },
              { label: "其他", value: "OTHER" },
            ]}
          />
        </Form.Item>
        <Form.Item name="ownerTeam" label="负责团队">
          <Input />
        </Form.Item>
        <Form.Item name="homepage" label="主页 / 文档">
          <Input />
        </Form.Item>
        <Form.Item name="tags" label="标签（逗号分隔）">
          <Input />
        </Form.Item>
        <Form.Item name="status" label="状态">
          <Select
            options={[
              { label: "活跃", value: "ACTIVE" },
              { label: "已弃用", value: "DEPRECATED" },
              { label: "已归档", value: "ARCHIVED" },
            ]}
          />
        </Form.Item>
      </Form>
    </Modal>
  );
}

