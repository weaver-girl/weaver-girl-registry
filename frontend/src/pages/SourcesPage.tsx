import { useCallback, useEffect, useState } from "react";
import { Alert, App, Button, Card, Form, Input, Modal, Select, Space, Table, Tag } from "antd";
import { SyncOutlined, PlusOutlined } from "@ant-design/icons";
import { api } from "../api/client";
import type { PluginSummary, SourceView, SyncResult } from "../api/types";
import { PageHeader } from "../components/PageHeader";
import { StatusTag } from "../components/StatusTags";
import { errorMessage, useAuth } from "../lib/auth";
import { relativeTime } from "../lib/format";

/** Sources page: registers where each plugin lives, and syncs GitHub facts on demand. */
export default function SourcesPage() {
  const { canWrite } = useAuth();
  const { message } = App.useApp();
  const [sources, setSources] = useState<SourceView[]>([]);
  const [plugins, setPlugins] = useState<PluginSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [createOpen, setCreateOpen] = useState(false);
  const [syncing, setSyncing] = useState<number | null>(null);
  const [syncResult, setSyncResult] = useState<SyncResult | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [sourceList, pluginPage] = await Promise.all([
        api.get<SourceView[]>("/api/sources"),
        api.get<{ items: PluginSummary[] }>("/api/plugins?size=100"),
      ]);
      setSources(sourceList);
      setPlugins(pluginPage.items);
      setError(null);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const sync = async (source: SourceView) => {
    setSyncing(source.id);
    try {
      const result = await api.post<SyncResult>(`/api/sources/${source.id}/sync`);
      setSyncResult(result);
      if (result.status === "OK") {
        message.success(`同步完成：${result.releases.length} 个 release，${result.tags.length} 个 tag`);
      } else {
        message.warning(result.status === "NO_TOKEN" ? "需要配置 GITHUB_TOKEN" : "同步失败，请看提示");
      }
      await load();
    } catch (e) {
      message.error(errorMessage(e));
    } finally {
      setSyncing(null);
    }
  };

  return (
    <>
      <PageHeader
        eyebrow="Sources"
        title="来源仓库"
        description="一个插件可以维护在多个仓库：主仓库、某个厂商分支、一个内部镜像。每个版本都记录它构建自哪个仓库与哪个 ref，发布记录因此可回溯。"
        actions={
          canWrite ? (
            <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreateOpen(true)}>
              登记仓库
            </Button>
          ) : null
        }
      />

      {error ? <Alert type="error" message={error} showIcon style={{ marginBottom: 14 }} /> : null}

      <Card className="card" style={{ padding: 0, marginBottom: 16 }}>
        <Table<SourceView>
          rowKey="id"
          loading={loading}
          dataSource={sources}
          pagination={false}
          locale={{ emptyText: "还没有登记来源仓库" }}
          columns={[
            {
              title: "仓库",
              dataIndex: "url",
              render: (url: string, row) => (
                <div>
                  <a href={url} target="_blank" rel="noreferrer" className="mono" style={{ wordBreak: "break-all" }}>
                    {url}
                  </a>
                  <div className="plugin-sub">
                    {row.provider}
                    {row.subdirectory ? ` · 子目录 ${row.subdirectory}` : ""}
                    {row.note ? ` · ${row.note}` : ""}
                  </div>
                </div>
              ),
            },
            {
              title: "关联插件",
              dataIndex: "pluginName",
              width: 160,
              render: (name?: string) => (name ? <Tag className="mono">{name}</Tag> : <span className="faint">未关联</span>),
            },
            { title: "ref", dataIndex: "defaultRef", width: 110, render: (v?: string) => <span className="mono">{v ?? "—"}</span> },
            {
              title: "最近同步",
              dataIndex: "lastSyncedAt",
              width: 150,
              render: (value: string | undefined, row) => (
                <div>
                  <div>{value ? relativeTime(value) : "从未"}</div>
                  {row.lastSyncStatus ? <StatusTag value={row.lastSyncStatus} /> : null}
                </div>
              ),
            },
            {
              title: "",
              width: 110,
              render: (_: unknown, row) => (
                <Space>
                  <Button
                    size="small"
                    icon={<SyncOutlined />}
                    loading={syncing === row.id}
                    onClick={() => void sync(row)}
                  >
                    同步
                  </Button>
                  {canWrite ? (
                    <Button
                      size="small"
                      type="text"
                      danger
                      onClick={async () => {
                        try {
                          await api.del(`/api/sources/${row.id}`);
                          await load();
                        } catch (e) {
                          message.error(errorMessage(e));
                        }
                      }}
                    >
                      删除
                    </Button>
                  ) : null}
                </Space>
              ),
            },
          ]}
        />
      </Card>

      <CreateSourceModal
        open={createOpen}
        plugins={plugins}
        onClose={() => setCreateOpen(false)}
        onCreated={() => {
          setCreateOpen(false);
          void load();
        }}
      />

      <Modal
        open={Boolean(syncResult)}
        title={syncResult?.repo ? syncResult.repo.fullName : "同步结果"}
        onCancel={() => setSyncResult(null)}
        footer={<Button onClick={() => setSyncResult(null)}>关闭</Button>}
        width={640}
      >
        {syncResult?.repo ? (
          <>
            <p className="muted" style={{ marginTop: 0 }}>
              {syncResult.repo.description ?? "无描述"} · {syncResult.repo.language ?? "—"} · ★ {syncResult.repo.stars} ·
              默认分支 <span className="mono">{syncResult.repo.defaultBranch}</span>
            </p>
            <h4 className="card-title">最近的 release</h4>
            {syncResult.releases.length === 0 ? (
              <p className="faint">仓库没有发布 release（可能只用 tag 发布）。</p>
            ) : (
              syncResult.releases.slice(0, 6).map((release) => (
                <div key={release.tag} style={{ padding: "8px 0", borderBottom: "1px solid var(--line)" }}>
                  <span className="version-pill">{release.tag}</span>{" "}
                  <span className="muted">{release.name}</span>
                  <span className="faint" style={{ float: "right", fontSize: 12 }}>
                    {release.publishedAt ? relativeTime(release.publishedAt) : ""}
                  </span>
                  <div className="faint" style={{ fontSize: 12, marginTop: 3 }}>
                    {release.assets.length} 个资产：{release.assets.slice(0, 4).map((a) => a.name).join(", ")}
                  </div>
                </div>
              ))
            )}
            <h4 className="card-title" style={{ marginTop: 16 }}>
              最近 tag
            </h4>
            <div style={{ display: "flex", gap: 6, flexWrap: "wrap" }}>
              {syncResult.tags.slice(0, 15).map((tag) => (
                <Tag key={tag.name} className="mono">
                  {tag.name}
                </Tag>
              ))}
              {syncResult.tags.length === 0 ? <span className="faint">无 tag</span> : null}
            </div>
          </>
        ) : (
          <p className="muted">没有拿到仓库信息。</p>
        )}
      </Modal>
    </>
  );
}

function CreateSourceModal({
  open,
  plugins,
  onClose,
  onCreated,
}: {
  open: boolean;
  plugins: PluginSummary[];
  onClose: () => void;
  onCreated: () => void;
}) {
  const { message } = App.useApp();
  const [form] = Form.useForm();
  const [saving, setSaving] = useState(false);

  const submit = async () => {
    const values = await form.validateFields();
    setSaving(true);
    try {
      await api.post("/api/sources", values);
      message.success("已登记");
      form.resetFields();
      onCreated();
    } catch (e) {
      message.error(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal open={open} title="登记来源仓库" onCancel={onClose} onOk={submit} confirmLoading={saving} width={560}>
      <Form form={form} layout="vertical" requiredMark={false}>
        <Form.Item
          name="url"
          label="仓库地址"
          rules={[{ required: true, message: "请填写仓库 URL" }]}
          extra="支持 GitHub / GitLab / Gitee / Bitbucket；GitHub 仓库可以在列表里点同步拉取 release 与 tag"
        >
          <Input placeholder="https://github.com/weaver-girl/weaver-girl-plugin-template" />
        </Form.Item>
        <Form.Item name="defaultRef" label="默认 ref" extra="分支、tag 或 commit；留空时同步会填入默认分支">
          <Input placeholder="main" />
        </Form.Item>
        <Form.Item name="subdirectory" label="子目录" extra="monorepo 里安放该插件的路径">
          <Input placeholder="plugins/my-plugin" />
        </Form.Item>
        <Form.Item name="pluginId" label="关联插件">
          <Select
            allowClear
            showSearch
            optionFilterProp="label"
            options={plugins.map((plugin) => ({ label: `${plugin.name} · ${plugin.displayName}`, value: plugin.id }))}
          />
        </Form.Item>
        <Form.Item name="note" label="备注">
          <Input placeholder="例如：厂商分支，仅用于 1.x 兼容" />
        </Form.Item>
      </Form>
    </Modal>
  );
}
