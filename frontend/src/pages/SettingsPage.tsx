import { useCallback, useEffect, useState } from "react";
import { Alert, App, Button, Card, Form, Input, Modal, Select, Switch, Table, Tabs, Tag, Typography } from "antd";
import { KeyOutlined, PlusOutlined, TeamOutlined } from "@ant-design/icons";
import { api } from "../api/client";
import type { TokenView, UserView } from "../api/types";
import { PageHeader } from "../components/PageHeader";
import { StatusTag, label } from "../components/StatusTags";
import { errorMessage, useAuth } from "../lib/auth";
import { fullTime, relativeTime } from "../lib/format";

export default function SettingsPage() {
  const { user, isAdmin } = useAuth();
  return (
    <>
      <PageHeader
        eyebrow="Settings"
        title="令牌与成员"
        description="CI 用令牌发布插件，人用账号登录控制台。令牌只显示一次明文，之后只保留哈希；成员由管理员创建。"
      />
      <Tabs
        items={[
          { key: "tokens", label: "CI 令牌", children: <TokensTab /> },
          { key: "password", label: "我的密码", children: <PasswordTab username={user?.username ?? ""} /> },
          ...(isAdmin ? [{ key: "users", label: "成员", children: <UsersTab /> }] : []),
        ]}
      />
    </>
  );
}

function TokensTab() {
  const { message } = App.useApp();
  const [tokens, setTokens] = useState<TokenView[]>([]);
  const [createOpen, setCreateOpen] = useState(false);
  const [created, setCreated] = useState<{ token: string; meta: TokenView } | null>(null);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setTokens(await api.get<TokenView[]>("/api/tokens"));
    } catch (e) {
      message.error(errorMessage(e));
    } finally {
      setLoading(false);
    }
  }, [message]);

  useEffect(() => {
    void load();
  }, [load]);

  return (
    <>
      <Card className="card" style={{ padding: 0 }}>
        <div style={{ padding: "14px 16px", display: "flex", justifyContent: "space-between", alignItems: "center" }}>
          <div>
            <div style={{ fontWeight: 550 }}>CI 令牌</div>
            <div className="faint" style={{ fontSize: 12 }}>
              以 <span className="mono">wgr_</span> 开头；按你的角色授权，可选择只读
            </div>
          </div>
          <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreateOpen(true)}>
            创建令牌
          </Button>
        </div>
        <Table<TokenView>
          rowKey="id"
          loading={loading}
          dataSource={tokens}
          pagination={false}
          locale={{ emptyText: "还没有令牌" }}
          columns={[
            { title: "名称", dataIndex: "name" },
            {
              title: "前缀",
              dataIndex: "prefix",
              render: (value: string) => <span className="mono">wgr_{value}_…</span>,
            },
            {
              title: "权限",
              dataIndex: "scopes",
              render: (value: string) => (value.includes("write") ? <Tag color="volcano">可写</Tag> : <Tag>只读</Tag>),
            },
            {
              title: "最近使用",
              dataIndex: "lastUsedAt",
              render: (value?: string) => <span className="muted">{value ? relativeTime(value) : "从未"}</span>,
            },
            {
              title: "到期",
              dataIndex: "expiresAt",
              render: (value?: string) => <span className="muted">{value ? fullTime(value) : "永久"}</span>,
            },
            {
              title: "状态",
              dataIndex: "revokedAt",
              render: (value?: string) => (value ? <Tag>已撤销 {relativeTime(value)}</Tag> : <Tag color="green">有效</Tag>),
            },
            {
              title: "",
              width: 90,
              render: (_: unknown, row) =>
                row.revokedAt ? null : (
                  <Button
                    size="small"
                    type="text"
                    danger
                    onClick={async () => {
                      try {
                        await api.del(`/api/tokens/${row.id}`);
                        message.success("已撤销");
                        await load();
                      } catch (e) {
                        message.error(errorMessage(e));
                      }
                    }}
                  >
                    撤销
                  </Button>
                ),
            },
          ]}
        />
      </Card>

      <CreateTokenModal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        onCreated={async (result) => {
          setCreateOpen(false);
          setCreated(result);
          await load();
        }}
      />

      <Modal
        open={Boolean(created)}
        title="令牌已创建"
        onCancel={() => setCreated(null)}
        footer={
          <Button type="primary" onClick={() => setCreated(null)}>
            我已保存
          </Button>
        }
      >
        <Alert
          type="warning"
          showIcon
          message="只显示这一次"
          description="关闭后无法再查看明文。把它写进 CI 的 secrets，不要提交到仓库。"
          style={{ marginBottom: 14 }}
        />
        <div className="code-band" style={{ wordBreak: "break-all", whiteSpace: "pre-wrap" }}>
          {created?.token}
        </div>
        <Typography.Paragraph copyable={{ text: created?.token }} style={{ marginTop: 12 }}>
          点击右侧图标复制
        </Typography.Paragraph>
      </Modal>
    </>
  );
}

function CreateTokenModal({
  open,
  onClose,
  onCreated,
}: {
  open: boolean;
  onClose: () => void;
  onCreated: (result: { token: string; meta: TokenView }) => void | Promise<void>;
}) {
  const { message } = App.useApp();
  const [form] = Form.useForm();
  const [saving, setSaving] = useState(false);
  const submit = async () => {
    const values = await form.validateFields();
    setSaving(true);
    try {
      const result = await api.post<{ token: string; meta: TokenView }>("/api/tokens", {
        ...values,
        writable: values.writable ? true : false,
        expiresInDays: values.expiresInDays ? Number(values.expiresInDays) : null,
      });
      form.resetFields();
      await onCreated(result);
    } catch (e) {
      message.error(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };
  return (
    <Modal open={open} title="创建 CI 令牌" onCancel={onClose} onOk={submit} confirmLoading={saving}>
      <Form form={form} layout="vertical" requiredMark={false} initialValues={{ writable: true }}>
        <Form.Item name="name" label="名称" rules={[{ required: true }]}>
          <Input placeholder="github-actions-release" prefix={<KeyOutlined />} />
        </Form.Item>
        <Form.Item name="writable" label="可写" valuePropName="checked" extra="只读令牌不能发布或修改版本">
          <Switch />
        </Form.Item>
        <Form.Item name="expiresInDays" label="有效期（天）" extra="留空为永久">
          <Input type="number" placeholder="90" />
        </Form.Item>
      </Form>
    </Modal>
  );
}

function PasswordTab({ username }: { username: string }) {
  const { message } = App.useApp();
  const [form] = Form.useForm();
  const [saving, setSaving] = useState(false);
  const submit = async () => {
    const values = await form.validateFields();
    setSaving(true);
    try {
      await api.post("/api/auth/password", values);
      message.success("密码已更新");
      form.resetFields();
    } catch (e) {
      message.error(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };
  return (
    <Card className="card" style={{ maxWidth: 480 }}>
      <h3 className="card-title">修改密码</h3>
      <p className="muted" style={{ marginTop: 0, fontSize: 12.5 }}>
        当前账号：<span className="mono">{username}</span>
      </p>
      <Form form={form} layout="vertical" requiredMark={false} onFinish={submit}>
        <Form.Item name="currentPassword" label="当前密码" rules={[{ required: true }]}>
          <Input.Password />
        </Form.Item>
        <Form.Item name="newPassword" label="新密码" rules={[{ required: true, min: 8, message: "至少 8 位" }]}>
          <Input.Password />
        </Form.Item>
        <Button type="primary" htmlType="submit" loading={saving}>
          保存
        </Button>
      </Form>
    </Card>
  );
}

function UsersTab() {
  const { message } = App.useApp();
  const [users, setUsers] = useState<UserView[]>([]);
  const [createOpen, setCreateOpen] = useState(false);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setUsers(await api.get<UserView[]>("/api/users"));
    } catch (e) {
      message.error(errorMessage(e));
    } finally {
      setLoading(false);
    }
  }, [message]);

  useEffect(() => {
    void load();
  }, [load]);

  return (
    <>
      <Card className="card" style={{ padding: 0 }}>
        <div style={{ padding: "14px 16px", display: "flex", justifyContent: "space-between", alignItems: "center" }}>
          <div>
            <div style={{ fontWeight: 550 }}>平台成员</div>
            <div className="faint" style={{ fontSize: 12 }}>
              只读成员可以浏览一切；维护者可以发布；管理员管理成员与令牌
            </div>
          </div>
          <Button type="primary" icon={<TeamOutlined />} onClick={() => setCreateOpen(true)}>
            添加成员
          </Button>
        </div>
        <Table<UserView>
          rowKey="id"
          loading={loading}
          dataSource={users}
          pagination={false}
          columns={[
            { title: "用户名", dataIndex: "username", render: (v: string) => <span className="mono">{v}</span> },
            { title: "显示名", dataIndex: "displayName" },
            { title: "角色", dataIndex: "role", render: (v: string) => <StatusTag value={v} text={label(v)} /> },
            {
              title: "启用",
              dataIndex: "enabled",
              render: (value: boolean, row) => (
                <Switch
                  checked={value}
                  size="small"
                  onChange={async (checked) => {
                    try {
                      await api.patch(`/api/users/${row.id}`, { enabled: checked });
                      await load();
                    } catch (e) {
                      message.error(errorMessage(e));
                    }
                  }}
                />
              ),
            },
            {
              title: "",
              width: 160,
              render: (_: unknown, row) => (
                <Select
                  size="small"
                  value={row.role}
                  style={{ width: 120 }}
                  onChange={async (role) => {
                    try {
                      await api.patch(`/api/users/${row.id}`, { role });
                      await load();
                    } catch (e) {
                      message.error(errorMessage(e));
                    }
                  }}
                  options={[
                    { label: "只读", value: "VIEWER" },
                    { label: "维护者", value: "MAINTAINER" },
                    { label: "管理员", value: "ADMIN" },
                  ]}
                />
              ),
            },
          ]}
        />
      </Card>
      <CreateUserModal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        onCreated={async () => {
          setCreateOpen(false);
          await load();
        }}
      />
    </>
  );
}

function CreateUserModal({
  open,
  onClose,
  onCreated,
}: {
  open: boolean;
  onClose: () => void;
  onCreated: () => void | Promise<void>;
}) {
  const { message } = App.useApp();
  const [form] = Form.useForm();
  const [saving, setSaving] = useState(false);
  const submit = async () => {
    const values = await form.validateFields();
    setSaving(true);
    try {
      await api.post("/api/users", values);
      message.success("已创建");
      form.resetFields();
      await onCreated();
    } catch (e) {
      message.error(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };
  return (
    <Modal open={open} title="添加成员" onCancel={onClose} onOk={submit} confirmLoading={saving}>
      <Form form={form} layout="vertical" requiredMark={false} initialValues={{ role: "VIEWER" }}>
        <Form.Item name="username" label="用户名" rules={[{ required: true }]}>
          <Input />
        </Form.Item>
        <Form.Item name="displayName" label="显示名">
          <Input />
        </Form.Item>
        <Form.Item name="role" label="角色">
          <Select
            options={[
              { label: "只读", value: "VIEWER" },
              { label: "维护者", value: "MAINTAINER" },
              { label: "管理员", value: "ADMIN" },
            ]}
          />
        </Form.Item>
        <Form.Item name="password" label="初始密码" rules={[{ required: true, min: 8, message: "至少 8 位" }]}>
          <Input.Password />
        </Form.Item>
      </Form>
    </Modal>
  );
}

