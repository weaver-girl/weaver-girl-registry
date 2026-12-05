import { useEffect, useState } from "react";
import { Alert, App, Button, Card, Input, Segmented, Select, Space, Table, Tag, Typography } from "antd";
import { CloudDownloadOutlined } from "@ant-design/icons";
import { api, getToken, query } from "../api/client";
import type { CatalogResponse, CatalogRow } from "../api/types";
import { PageHeader } from "../components/PageHeader";
import { StatusTag } from "../components/StatusTags";
import { shortHash } from "../lib/format";
import { errorMessage } from "../lib/auth";

/**
 * The public catalogue, rendered inside the console so an operator can see exactly what a
 * plugin author sees. It talks to the unauthenticated /api/public/catalog endpoint.
 */
export default function CatalogPage() {
  const { message } = App.useApp();
  const [data, setData] = useState<CatalogResponse | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [q, setQ] = useState("");
  const [category, setCategory] = useState("");
  const [framework, setFramework] = useState("");
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    setLoading(true);
    api
      .get<CatalogResponse>(`/api/public/catalog${query({ q, category, framework, size: 100 })}`)
      .then((result) => {
        setData(result);
        setError(null);
      })
      .catch((e) => setError(errorMessage(e)))
      .finally(() => setLoading(false));
  }, [q, category, framework]);

  const download = async (row: CatalogRow) => {
    if (!row.latestVersion) return;
    try {
      const headers: HeadersInit = {};
      const token = getToken();
      if (token) headers.Authorization = `Bearer ${token}`;
      const response = await fetch(
        `/api/public/plugins/${row.name}/${row.latestVersion}/download`,
        { headers },
      );
      if (!response.ok) throw new Error(`下载失败（${response.status}）`);
      const blob = await response.blob();
      const link = document.createElement("a");
      link.href = URL.createObjectURL(blob);
      link.download = `${row.artifact}-${row.latestVersion}.jar`;
      link.click();
      URL.revokeObjectURL(link.href);
    } catch (e) {
      message.error(errorMessage(e));
    }
  };

  return (
    <>
      <PageHeader
        eyebrow="Catalog"
        title="插件目录"
        description="对使用方公开的目录：内置能力插件与第三方插件放在同一张表里，按框架与类别筛选，给出固定版本的下载地址与校验和。"
      />

      <div className="card" style={{ padding: 14, marginBottom: 14 }}>
        <Space wrap>
          <Input.Search
            style={{ width: 280 }}
            allowClear
            placeholder="搜索插件名、描述、标签"
            onSearch={(value) => setQ(value)}
          />
          <Select
            value={category}
            style={{ width: 180 }}
            onChange={setCategory}
            options={[
              { label: "全部类别", value: "" },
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
          <Input
            style={{ width: 200 }}
            placeholder="框架过滤，如 spring"
            value={framework}
            onChange={(event) => setFramework(event.target.value)}
            allowClear
          />
          <Segmented
            options={[
              { label: "全部", value: "" },
              { label: "有已发布版本", value: "published" },
            ]}
          />
        </Space>
      </div>

      {error ? <Alert type="error" message={error} showIcon style={{ marginBottom: 14 }} /> : null}

      <div style={{ display: "flex", gap: 6, flexWrap: "wrap", marginBottom: 14 }}>
        {data
          ? Object.entries(data.categories)
              .filter(([, count]) => count > 0)
              .map(([key, count]) => (
                <Tag key={key} style={{ cursor: "pointer" }} onClick={() => setCategory(key)}>
                  {categoryLabel(key)} · {count}
                </Tag>
              ))
          : null}
      </div>

      <Card className="card" style={{ padding: 0 }}>
        <Table<CatalogRow>
          rowKey="name"
          loading={loading}
          scroll={{ x: 900 }}
          dataSource={(data?.items ?? []).filter((row) => row.publishedVersions > 0)}
          pagination={{ pageSize: 20, showSizeChanger: false }}
          columns={[
            {
              title: "插件",
              dataIndex: "name",
              render: (name: string, row) => (
                <div>
                  <div className="plugin-name">{name}</div>
                  <div className="plugin-sub">
                    {row.displayName}
                    {row.description ? ` · ${row.description}` : ""}
                  </div>
                </div>
              ),
            },
            {
              title: "类别",
              dataIndex: "categoryLabel",
              width: 100,
              render: (value: string) => <span className="muted">{value}</span>,
            },
            {
              title: "版本",
              dataIndex: "latestVersion",
              width: 190,
              render: (version: string | undefined, row) =>
                version ? (
                  <div>
                    <span className="version-pill">{version}</span>
                    <div style={{ marginTop: 3 }}>
                      <StatusTag value={row.latestVerification} />
                    </div>
                  </div>
                ) : (
                  <span className="faint">未发布</span>
                ),
            },
            {
              title: "框架",
              dataIndex: "targetFrameworks",
              render: (frameworks?: string[]) =>
                frameworks && frameworks.length ? (
                  frameworks.slice(0, 4).map((frameworkName) => (
                    <Tag key={frameworkName} style={{ marginInlineEnd: 4 }}>
                      {frameworkName}
                    </Tag>
                  ))
                ) : (
                  <span className="faint">—</span>
                ),
            },
            {
              title: "校验和",
              dataIndex: "checksumSha256",
              width: 130,
              render: (value?: string) => (
                <Typography.Text copyable={value ? { text: value, tooltips: ["复制", "已复制"] } : false} className="mono faint" style={{ fontSize: 11.5 }}>
                  {shortHash(value)}
                </Typography.Text>
              ),
            },
            {
              title: "",
              width: 90,
              render: (_: unknown, row) =>
                row.checksumSha256 ? (
                  <Button size="small" type="text" icon={<CloudDownloadOutlined />} onClick={() => void download(row)}>
                    jar
                  </Button>
                ) : null,
            },
          ]}
        />
      </Card>

      <p className="faint" style={{ fontSize: 12, marginTop: 12 }}>
        目录数据来自 <span className="mono">/api/public/catalog</span>；使用方不需要登录即可读取，下载走公开的版本地址。
        {data ? ` 共 ${data.total} 条。` : ""}
      </p>
    </>
  );
}

function categoryLabel(key: string) {
  const labels: Record<string, string> = {
    INSTRUMENTATION: "插桩",
    WEB: "Web",
    RPC: "RPC",
    DATABASE: "数据库",
    CACHE: "缓存",
    MESSAGING: "消息",
    OBSERVABILITY: "可观测",
    RUNTIME: "运行时",
    SECURITY: "安全",
    OTHER: "其他",
  };
  return labels[key] ?? key;
}

