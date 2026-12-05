import { useEffect, useState } from "react";
import { Alert, Card, Input, Select, Space, Table, Tag } from "antd";
import { api, query } from "../api/client";
import type { AuditEntry } from "../api/types";
import { PageHeader } from "../components/PageHeader";
import { fullTime } from "../lib/format";
import { errorMessage } from "../lib/auth";

const ACTIONS = [
  { label: "全部动作", value: "" },
  { label: "发布版本", value: "VERSION_PUBLISH" },
  { label: "保存草稿", value: "VERSION_DRAFT" },
  { label: "发布草稿", value: "VERSION_PUBLISHED" },
  { label: "撤回版本", value: "VERSION_YANKED" },
  { label: "更新版本", value: "VERSION_UPDATE" },
  { label: "固定清单项", value: "SET_ITEM_PUT" },
];

export default function AuditPage() {
  const [items, setItems] = useState<AuditEntry[]>([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(0);
  const [action, setAction] = useState("");
  const [targetType, setTargetType] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    setLoading(true);
    api
      .get<{ items: AuditEntry[]; total: number }>(
        `/api/audit${query({ action, targetType, page, size: 50 })}`,
      )
      .then((result) => {
        setItems(result.items);
        setTotal(result.total);
        setError(null);
      })
      .catch((e) => setError(errorMessage(e)))
      .finally(() => setLoading(false));
  }, [action, targetType, page]);

  return (
    <>
      <PageHeader
        eyebrow="Audit"
        title="审计日志"
        description="每一次改变状态的操作都留痕：谁（人或 CI 令牌）、什么时候、从什么状态到什么状态。被拒绝的请求不会留下记录，留下的记录一定是成功的变更。"
      />

      {error ? <Alert type="error" message={error} showIcon style={{ marginBottom: 14 }} /> : null}

      <div className="card" style={{ padding: 14, marginBottom: 14 }}>
        <Space wrap>
          <Select style={{ width: 200 }} value={action} onChange={setAction} options={ACTIONS} />
          <Select
            style={{ width: 180 }}
            value={targetType}
            onChange={setTargetType}
            options={[
              { label: "全部目标", value: "" },
              { label: "插件版本", value: "PLUGIN_VERSION" },
              { label: "部署清单", value: "PLUGIN_SET" },
            ]}
          />
          <Input.Search placeholder="按操作者过滤（后端暂未支持，先用动作筛选）" disabled style={{ width: 280 }} />
        </Space>
      </div>

      <Card className="card" style={{ padding: 0 }}>
        <Table<AuditEntry>
          rowKey="id"
          loading={loading}
          dataSource={items}
          pagination={{
            current: page + 1,
            pageSize: 50,
            total,
            onChange: (next) => setPage(next - 1),
            showTotal: (count) => `共 ${count} 条`,
          }}
          columns={[
            {
              title: "时间",
              dataIndex: "createdAt",
              width: 170,
              render: (value: string) => <span className="mono" style={{ fontSize: 12 }}>{fullTime(value)}</span>,
            },
            {
              title: "操作者",
              dataIndex: "actor",
              width: 150,
              render: (value: string, row) => (
                <span>
                  {value} <Tag style={{ marginLeft: 4 }}>{row.actorType === "token" ? "CI" : "用户"}</Tag>
                </span>
              ),
            },
            { title: "动作", dataIndex: "action", width: 170, render: (value: string) => <span className="mono">{value}</span> },
            {
              title: "目标",
              dataIndex: "targetLabel",
              render: (value: string | undefined, row) => (
                <div>
                  <div className="mono">{value ?? row.targetId ?? "—"}</div>
                  <div className="plugin-sub">{row.targetType}</div>
                </div>
              ),
            },
            {
              title: "详情",
              dataIndex: "detail",
              render: (value: string | undefined) => (
                <span className="faint mono" style={{ fontSize: 11.5, wordBreak: "break-all" }}>
                  {prettyDetail(value)}
                </span>
              ),
            },
            { title: "来源 IP", dataIndex: "ip", width: 130, render: (v?: string) => <span className="faint mono">{v ?? "—"}</span> },
          ]}
        />
      </Card>
    </>
  );
}

function prettyDetail(value?: string): string {
  if (!value) return "—";
  // The backend stores Map.toString(); render the common shapes a little nicer.
  return value.replace(/^\{|\}$/g, "").replace(/, /g, " · ");
}
