import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { Alert, Button, Progress, Skeleton, Table, Tag } from "antd";
import { CloudUploadOutlined } from "@ant-design/icons";
import { api } from "../api/client";
import type { Dashboard } from "../api/types";
import { PageHeader } from "../components/PageHeader";
import { StatusTag } from "../components/StatusTags";
import { relativeTime } from "../lib/format";

const CATEGORY_COLORS = ["#a94c29", "#476b58", "#33628f", "#5a5680", "#8a5a3c", "#3f6a5c", "#6e6d67"];

export default function DashboardPage() {
  const [data, setData] = useState<Dashboard | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    api
      .get<Dashboard>("/api/dashboard")
      .then(setData)
      .catch((e) => setError(e instanceof Error ? e.message : String(e)));
  }, []);

  if (error) {
    return <Alert type="error" message="工作台加载失败" description={error} showIcon />;
  }
  if (!data) {
    return <Skeleton active paragraph={{ rows: 8 }} />;
  }

  const categories = Object.entries(data.byCategory).sort((a, b) => b[1] - a[1]);
  const maxCategory = Math.max(1, ...categories.map(([, value]) => value));
  const verified = (data.byVerification.PASS ?? 0) + (data.byVerification.WARN ?? 0);
  const coverage = data.versions === 0 ? 0 : Math.round((verified / data.versions) * 100);

  return (
    <>
      <PageHeader
        eyebrow="Overview"
        title="工作台"
        description="插件身份、发布版本、校验结果与交付清单的当前状态。数字来自注册表本身，而不是某个 agent 的上报。"
        actions={
          <>
            <Link to="/verify">
              <Button>先校验一个 jar</Button>
            </Link>
            <Link to="/publish">
              <Button type="primary" icon={<CloudUploadOutlined />}>
                发布版本
              </Button>
            </Link>
          </>
        }
      />

      <div className="stat-grid">
        <Stat label="插件身份" value={data.plugins} hint={`${data.activePlugins} 个活跃`} />
        <Stat label="发布版本" value={data.publishedVersions} hint={`共 ${data.versions} 个版本记录`} />
        <Stat label="草稿" value={data.draftVersions} hint="尚未进入下载路径" />
        <Stat label="校验警告" value={data.verificationWarnings} hint="可发布，但有需关注项" />
        <Stat label="来源仓库" value={data.sources} hint={`${data.staleSources.length} 个待同步`} />
        <Stat label="部署清单" value={data.pluginSets} hint="固定版本集合" />
      </div>

      <div className="grid-2" style={{ marginBottom: 16 }}>
        <div className="card">
          <h3 className="card-title">最近发布</h3>
          {data.recentReleases.length === 0 ? (
            <p className="muted" style={{ padding: "20px 0" }}>
              近 30 天还没有发布记录。
            </p>
          ) : (
            <Table
              size="small"
              pagination={false}
              rowKey={(row) => `${row.plugin}:${row.version}`}
              dataSource={data.recentReleases}
              columns={[
                {
                  title: "插件",
                  dataIndex: "plugin",
                  render: (name: string, row) => (
                    <Link to={`/plugins/${name}`} className="plugin-name">
                      {name}
                      <span className="version-pill" style={{ marginLeft: 8 }}>
                        {row.version}
                      </span>
                    </Link>
                  ),
                },
                { title: "通道", dataIndex: "channel", width: 90, render: (v: string) => <StatusTag value={v} /> },
                {
                  title: "校验",
                  dataIndex: "verification",
                  width: 80,
                  render: (v: string) => <StatusTag value={v} />,
                },
                {
                  title: "时间",
                  dataIndex: "publishedAt",
                  width: 110,
                  render: (v: string) => <span className="muted">{relativeTime(v)}</span>,
                },
              ]}
            />
          )}
        </div>

        <div className="card">
          <h3 className="card-title">按类别分布</h3>
          <div style={{ display: "flex", flexDirection: "column", gap: 10, marginTop: 4 }}>
            {categories.length === 0 ? (
              <p className="muted">暂无插件。</p>
            ) : (
              categories.map(([name, count], index) => (
                <div key={name}>
                  <div style={{ display: "flex", justifyContent: "space-between", fontSize: 12.5, marginBottom: 3 }}>
                    <span>{name}</span>
                    <span className="muted">{count}</span>
                  </div>
                  <div style={{ background: "var(--surface)", borderRadius: 3, height: 6 }}>
                    <div
                      style={{
                        width: `${(count / maxCategory) * 100}%`,
                        background: CATEGORY_COLORS[index % CATEGORY_COLORS.length],
                        height: 6,
                        borderRadius: 3,
                      }}
                    />
                  </div>
                </div>
              ))
            )}
          </div>
        </div>
      </div>

      <div className="grid-2">
        <div className="card">
          <h3 className="card-title">校验覆盖率</h3>
          <div style={{ display: "flex", alignItems: "center", gap: 24 }}>
            <Progress
              type="circle"
              percent={coverage}
              size={96}
              strokeColor="#476b58"
              trailColor="var(--surface-2)"
              format={(value) => <span style={{ fontFamily: "var(--serif)", fontSize: 20 }}>{value}%</span>}
            />
            <div>
              <p style={{ margin: 0 }}>
                {verified} / {data.versions} 个版本带有可追溯的校验报告。
              </p>
              <p className="muted" style={{ marginTop: 6, marginBottom: 6, fontSize: 12.5, lineHeight: 1.7 }}>
                未校验（NONE）只可能来自手工录入的版本；上传 jar 的版本总会带一份报告。校验报告会在版本详情里保留，
                重新校验会生成新报告而不覆盖旧的结论。
              </p>
              <div style={{ display: "flex", gap: 6 }}>
                {(Object.entries(data.byVerification) as [string, number][]).map(([key, value]) => (
                  <Tag key={key} color={key === "PASS" ? "green" : key === "WARN" ? "gold" : key === "FAIL" ? "red" : "default"}>
                    {key} {value}
                  </Tag>
                ))}
              </div>
            </div>
          </div>
        </div>

        <div className="card">
          <h3 className="card-title">需要同步的来源仓库</h3>
          {data.staleSources.length === 0 ? (
            <p className="muted">
              全部来源在 30 天内同步过。<Link to="/sources">管理来源仓库</Link>
            </p>
          ) : (
            <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
              {data.staleSources.slice(0, 5).map((source) => (
                <div key={source.id} style={{ display: "flex", justifyContent: "space-between", gap: 10 }}>
                  <span className="mono" style={{ wordBreak: "break-all" }}>
                    {source.url}
                  </span>
                  <StatusTag value={source.status} />
                </div>
              ))}
              <Link to="/sources">查看全部 →</Link>
            </div>
          )}
        </div>
      </div>
    </>
  );
}

function Stat({ label, value, hint }: { label: string; value: number; hint: string }) {
  return (
    <div className="stat">
      <div className="stat-label">{label}</div>
      <div className="stat-value">{value}</div>
      <div className="stat-hint">{hint}</div>
    </div>
  );
}
