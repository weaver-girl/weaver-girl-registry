import { useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { Alert, Button, Input, Segmented, Select, Space, Table, Tag } from "antd";
import { api, query } from "../api/client";
import type { PageResponse, PluginSummary } from "../api/types";
import { PageHeader } from "../components/PageHeader";
import { StatusTag } from "../components/StatusTags";
import { relativeTime } from "../lib/format";
import { useAuth } from "../lib/auth";

const STATUS_OPTIONS = [
  { label: "全部状态", value: "" },
  { label: "活跃", value: "ACTIVE" },
  { label: "已弃用", value: "DEPRECATED" },
  { label: "已归档", value: "ARCHIVED" },
];

export default function PluginsPage() {
  const { canWrite } = useAuth();
  const [data, setData] = useState<PageResponse<PluginSummary> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [q, setQ] = useState("");
  const [status, setStatus] = useState("");
  const [category, setCategory] = useState("");
  const [page, setPage] = useState(0);

  const load = useMemo(
    () => async () => {
      setLoading(true);
      try {
        const result = await api.get<PageResponse<PluginSummary>>(
          `/api/plugins${query({ q, status, category, page, size: 20 })}`,
        );
        setData(result);
        setError(null);
      } catch (e) {
        setError(e instanceof Error ? e.message : String(e));
      } finally {
        setLoading(false);
      }
    },
    [q, status, category, page],
  );

  useEffect(() => {
    void load();
  }, [load]);

  return (
    <>
      <PageHeader
        eyebrow="Plugins"
        title="插件与版本"
        description="每个插件是一个稳定身份（加载器按它匹配配置与依赖），版本是不可变的历史记录。内置能力插件在初始化时已进入目录，上传 jar 即把版本挂到身份上。"
        actions={
          canWrite ? (
            <>
              <Link to="/verify">
                <Button>校验 jar</Button>
              </Link>
              <Link to="/publish">
                <Button type="primary">发布版本</Button>
              </Link>
            </>
          ) : null
        }
      />

      <div className="card" style={{ padding: 14, marginBottom: 14 }}>
        <Space wrap>
          <Input.Search
            placeholder="搜索插件名、描述、标签"
            allowClear
            style={{ width: 280 }}
            onSearch={(value) => {
              setPage(0);
              setQ(value);
            }}
          />
          <Select
            value={category}
            style={{ width: 180 }}
            onChange={(value) => {
              setPage(0);
              setCategory(value);
            }}
            options={[
              { label: "全部类别", value: "" },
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
          <Segmented
            options={STATUS_OPTIONS}
            value={status}
            onChange={(value) => {
              setPage(0);
              setStatus(String(value));
            }}
          />
        </Space>
      </div>

      {error ? <Alert type="error" message={error} showIcon style={{ marginBottom: 14 }} /> : null}

      <div className="card" style={{ padding: 0 }}>
        <Table<PluginSummary>
          rowKey="id"
          loading={loading}
          scroll={{ x: 980 }}
          dataSource={data?.items ?? []}
          pagination={{
            current: page + 1,
            pageSize: 20,
            total: data?.total ?? 0,
            onChange: (next) => setPage(next - 1),
            showTotal: (total) => `共 ${total} 个插件`,
          }}
          columns={[
            {
              title: "插件",
              dataIndex: "name",
              render: (name: string, row) => (
                <div>
                  <Link to={`/plugins/${name}`} className="plugin-name">
                    {name}
                  </Link>
                  <div className="plugin-sub">
                    {row.displayName} · <span className="mono">{row.artifactName}</span>
                  </div>
                </div>
              ),
            },
            {
              title: "类别",
              dataIndex: "categoryLabel",
              width: 120,
              render: (value: string, row) => (
                <span className="muted" title={row.category}>
                  {value}
                </span>
              ),
            },
            {
              title: "最新版本",
              dataIndex: "latestVersion",
              width: 170,
              render: (version: string | undefined, row) =>
                version ? (
                  <span style={{ display: "inline-flex", gap: 6, alignItems: "center" }}>
                    <span className="version-pill">{version}</span>
                    <StatusTag value={row.latestStatus} />
                  </span>
                ) : (
                  <span className="faint">尚无版本</span>
                ),
            },
            {
              title: "校验",
              dataIndex: "latestVerification",
              width: 90,
              render: (value: string | undefined) => (value ? <StatusTag value={value} /> : <span className="faint">—</span>),
            },
            {
              title: "版本数",
              dataIndex: "versionCount",
              width: 90,
              render: (value: number, row) => (
                <span>
                  {value}
                  <span className="faint"> / {row.publishedCount} 已发布</span>
                </span>
              ),
            },
            {
              title: "标签",
              dataIndex: "tags",
              render: (tags: string[]) => (
                <span style={{ display: "inline-flex", gap: 4, flexWrap: "wrap" }}>
                  {tags.slice(0, 4).map((tag) => (
                    <Tag key={tag} style={{ marginInlineEnd: 0 }}>
                      {tag}
                    </Tag>
                  ))}
                </span>
              ),
            },
            {
              title: "最近发布",
              dataIndex: "latestPublishedAt",
              width: 110,
              render: (value?: string) => <span className="muted">{relativeTime(value)}</span>,
            },
          ]}
        />
      </div>
    </>
  );
}
