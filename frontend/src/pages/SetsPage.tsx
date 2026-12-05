import { useCallback, useEffect, useState } from "react";
import { Alert, App, Button, Card, Empty, Form, Input, Modal, Select, Space, Table, Tag, Typography } from "antd";
import { PlusOutlined, DownloadOutlined, FileTextOutlined } from "@ant-design/icons";
import { api } from "../api/client";
import type { Manifest, PluginSet } from "../api/types";
import { PageHeader } from "../components/PageHeader";
import { errorMessage, useAuth } from "../lib/auth";
import { relativeTime } from "../lib/format";

/** Deployment sets: pinned plugin versions exported as a reproducible manifest. */
export default function SetsPage() {
  const { canWrite } = useAuth();
  const { message } = App.useApp();
  const [sets, setSets] = useState<PluginSet[]>([]);
  const [selected, setSelected] = useState<PluginSet | null>(null);
  const [manifest, setManifest] = useState<Manifest | null>(null);
  const [yaml, setYaml] = useState<string>("");
  const [createOpen, setCreateOpen] = useState(false);
  const [addOpen, setAddOpen] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const list = await api.get<PluginSet[]>("/api/sets");
      setSets(list);
      if (list.length && !selected) {
        setSelected(list[0]);
      }
    } catch (e) {
      setError(errorMessage(e));
    }
  }, [selected]);

  const loadManifest = useCallback(async (slug: string) => {
    try {
      const [manifestResult, yamlText] = await Promise.all([
        api.get<Manifest>(`/api/sets/${slug}/manifest`),
        api.text(`/api/sets/${slug}/manifest.yaml`),
      ]);
      setManifest(manifestResult);
      setYaml(yamlText);
    } catch (e) {
      setManifest(null);
      setYaml("");
      message.error(errorMessage(e));
    }
  }, [message]);

  useEffect(() => {
    void load();
  }, [load]);

  useEffect(() => {
    if (selected) void loadManifest(selected.slug);
  }, [selected, loadManifest]);

  return (
    <>
      <PageHeader
        eyebrow="Deployment"
        title="部署清单"
        description="部署到某个环境时到底该放哪些 jar、各是哪个版本，在这里固定下来。清单导出的是具体版本、sha256 与下载地址，不跟随“最新”。"
        actions={
          canWrite ? (
            <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreateOpen(true)}>
              新建清单
            </Button>
          ) : null
        }
      />

      {error ? <Alert type="error" message={error} showIcon style={{ marginBottom: 14 }} /> : null}

      <div className="grid-2">
        <div>
          <Card className="card" style={{ padding: 0 }}>
            <Table<PluginSet>
              rowKey="id"
              dataSource={sets}
              pagination={false}
              locale={{ emptyText: "还没有部署清单" }}
              onRow={(row) => ({ onClick: () => setSelected(row), style: { cursor: "pointer" } })}
              rowClassName={(row) => (selected?.id === row.id ? "selected-row" : "")}
              columns={[
                {
                  title: "清单",
                  dataIndex: "name",
                  render: (name: string, row) => (
                    <div>
                      <div className="plugin-name">{name}</div>
                      <div className="plugin-sub mono">{row.slug}</div>
                    </div>
                  ),
                },
                { title: "固定插件", dataIndex: "items", width: 100, render: (items) => <span>{items.length} 个</span> },
                {
                  title: "更新",
                  dataIndex: "updatedAt",
                  width: 110,
                  render: (value: string) => <span className="muted">{relativeTime(value)}</span>,
                },
              ]}
            />
          </Card>
        </div>

        <div>
          {selected ? (
            <Card className="card">
              <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", gap: 12 }}>
                <div>
                  <h3 style={{ margin: 0, fontFamily: "var(--serif)", fontSize: 18 }}>{selected.name}</h3>
                  <p className="muted" style={{ margin: "4px 0 0", fontSize: 12.5 }}>
                    {selected.description || "无描述"} · 维护者 {selected.owner}
                  </p>
                </div>
                {canWrite ? (
                  <Button icon={<PlusOutlined />} size="small" onClick={() => setAddOpen(true)}>
                    固定版本
                  </Button>
                ) : null}
              </div>

              <Table
                rowKey="pluginName"
                size="small"
                style={{ marginTop: 12 }}
                pagination={false}
                dataSource={selected.items}
                locale={{ emptyText: "还没有固定任何插件版本" }}
                columns={[
                  { title: "插件", dataIndex: "pluginName", render: (v: string) => <span className="mono">{v}</span> },
                  { title: "版本", dataIndex: "version", width: 110, render: (v: string) => <span className="version-pill">{v}</span> },
                  {
                    title: "",
                    width: 60,
                    render: (_: unknown, row) =>
                      canWrite ? (
                        <Button
                          type="text"
                          size="small"
                          danger
                          onClick={async () => {
                            try {
                              await api.del(`/api/sets/${selected.slug}/items/${row.pluginName}`);
                              const [refresh, manifestResult] = await Promise.all([
                                api.get<PluginSet>(`/api/sets/${selected.slug}`),
                                api.get<Manifest>(`/api/sets/${selected.slug}/manifest`),
                              ]);
                              setSelected(refresh);
                              setManifest(manifestResult);
                              await loadManifest(selected.slug);
                            } catch (e) {
                              message.error(errorMessage(e));
                            }
                          }}
                        >
                          移除
                        </Button>
                      ) : null,
                  },
                ]}
              />

              <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginTop: 18 }}>
                <h4 className="card-title" style={{ margin: 0 }}>
                  部署清单（YAML）
                </h4>
                <Space>
                  <Button
                    size="small"
                    icon={<DownloadOutlined />}
                    onClick={() => {
                      const blob = new Blob([yaml], { type: "text/yaml" });
                      const link = document.createElement("a");
                      link.href = URL.createObjectURL(blob);
                      link.download = `${selected.slug}-manifest.yaml`;
                      link.click();
                      URL.revokeObjectURL(link.href);
                    }}
                  >
                    下载
                  </Button>
                  <Typography.Text copyable={{ text: yaml }}>
                    <Button size="small" icon={<FileTextOutlined />}>
                      复制
                    </Button>
                  </Typography.Text>
                </Space>
              </div>
              <pre className="code-band" style={{ marginTop: 10, maxHeight: 360 }}>
                {yaml || "…"}
              </pre>
              {manifest && manifest.unresolved.length ? (
                <Alert
                  type="warning"
                  showIcon
                  style={{ marginTop: 12 }}
                  message="有依赖无法解析"
                  description={
                    <div>
                      以下依赖不在清单里，注册表也找不到已发布版本：
                      <div>
                        {manifest.unresolved.map((name) => (
                          <Tag key={name} className="mono" color="red">
                            {name}
                          </Tag>
                        ))}
                      </div>
                    </div>
                  }
                />
              ) : null}
              {manifest ? (
                <p className="faint" style={{ fontSize: 12, marginTop: 10 }}>
                  清单共 {manifest.entries.length} 个 jar（含依赖展开），每个都带 sha256；下载地址相对注册表根路径。
                </p>
              ) : null}
            </Card>
          ) : (
            <Card className="card">
              <Empty description="选择左侧一个清单，或新建一个" />
            </Card>
          )}
        </div>
      </div>

      <CreateSetModal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        onCreated={async (created) => {
          setCreateOpen(false);
          setSelected(created);
          await load();
          await loadManifest(created.slug);
        }}
      />

      {selected ? (
        <AddItemModal
          open={addOpen}
          setSlug={selected.slug}
          onClose={() => setAddOpen(false)}
          onDone={async () => {
            setAddOpen(false);
            const refreshed = await api.get<PluginSet>(`/api/sets/${selected.slug}`);
            setSelected(refreshed);
            await loadManifest(selected.slug);
            await load();
          }}
        />
      ) : null}
    </>
  );
}

function CreateSetModal({
  open,
  onClose,
  onCreated,
}: {
  open: boolean;
  onClose: () => void;
  onCreated: (created: PluginSet) => void | Promise<void>;
}) {
  const { message } = App.useApp();
  const [form] = Form.useForm();
  const [saving, setSaving] = useState(false);
  const submit = async () => {
    const values = await form.validateFields();
    setSaving(true);
    try {
      const created = await api.post<PluginSet>("/api/sets", values);
      message.success("已创建");
      form.resetFields();
      await onCreated(created);
    } catch (e) {
      message.error(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };
  return (
    <Modal open={open} title="新建部署清单" onCancel={onClose} onOk={submit} confirmLoading={saving}>
      <Form form={form} layout="vertical" requiredMark={false}>
        <Form.Item name="slug" label="slug" rules={[{ required: true }]} extra="小写字母、数字、连字符；URL 与导出文件名使用">
          <Input placeholder="prod-web" />
        </Form.Item>
        <Form.Item name="name" label="名称" rules={[{ required: true }]}>
          <Input placeholder="生产 Web 集群" />
        </Form.Item>
        <Form.Item name="description" label="描述">
          <Input.TextArea rows={2} />
        </Form.Item>
      </Form>
    </Modal>
  );
}

function AddItemModal({
  open,
  setSlug,
  onClose,
  onDone,
}: {
  open: boolean;
  setSlug: string;
  onClose: () => void;
  onDone: () => void | Promise<void>;
}) {
  const { message } = App.useApp();
  const [form] = Form.useForm();
  const [plugins, setPlugins] = useState<{ label: string; value: string }[]>([]);
  const [versions, setVersions] = useState<{ label: string; value: string }[]>([]);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!open) return;
    api
      .get<{ items: { name: string; displayName: string }[] }>("/api/plugins?size=100")
      .then((page) => setPlugins(page.items.map((p) => ({ label: `${p.name} · ${p.displayName}`, value: p.name }))))
      .catch(() => undefined);
  }, [open]);

  const loadVersions = async (plugin: string) => {
    try {
      const detail = await api.get<{ versions: { version: string; status: string }[] }>(`/api/plugins/${plugin}`);
      setVersions(
        detail.versions
          .filter((v) => v.status === "PUBLISHED")
          .map((v) => ({ label: v.version, value: v.version })),
      );
    } catch {
      setVersions([]);
    }
  };

  const submit = async () => {
    const values = await form.validateFields();
    setSaving(true);
    try {
      await api.put(`/api/sets/${setSlug}/items`, values);
      message.success("已固定");
      form.resetFields();
      await onDone();
    } catch (e) {
      message.error(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal open={open} title="固定插件版本" onCancel={onClose} onOk={submit} confirmLoading={saving}>
      <Form form={form} layout="vertical" requiredMark={false}>
        <Form.Item name="plugin" label="插件" rules={[{ required: true }]}>
          <Select showSearch optionFilterProp="label" options={plugins} onChange={(value) => void loadVersions(value)} />
        </Form.Item>
        <Form.Item name="version" label="版本" rules={[{ required: true }]} extra="只能固定已发布版本">
          <Select options={versions} placeholder="先选插件" />
        </Form.Item>
        <Form.Item name="reason" label="加入原因">
          <Input placeholder="例如：该服务使用 Spring Boot 2.7，需要 1.x 兼容版本" />
        </Form.Item>
      </Form>
    </Modal>
  );
}
