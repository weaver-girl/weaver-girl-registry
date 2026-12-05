import { Badge, Button, Descriptions, Drawer, Modal, Spin, Steps, Tabs, Tag } from "antd";
import type { Check, PluginVersionView, Severity } from "../api/types";
import { bytes, fullTime, relativeTime, shortHash } from "../lib/format";
import { StatusTag } from "./StatusTags";
import { CopyField } from "./PageHeader";

const SEVERITY_COLORS: Record<Severity, string> = {
  ERROR: "#a13c35",
  WARN: "#8a5a3c",
  INFO: "#33628f",
  PASS: "#3f6a5c",
};

export function VerificationCard({
  verdict,
  summary,
  format,
  checks,
  extracted,
  sha256,
  filename,
  sizeBytes,
  showExtracted = true,
}: {
  verdict: "PASS" | "WARN" | "FAIL";
  summary: string;
  format: string;
  checks: Check[];
  extracted: Record<string, unknown>;
  sha256?: string;
  filename?: string;
  sizeBytes?: number;
  showExtracted?: boolean;
}) {
  const errors = checks.filter((c) => c.severity === "ERROR");
  const warnings = checks.filter((c) => c.severity === "WARN");
  const passes = checks.filter((c) => c.severity === "PASS");
  const infos = checks.filter((c) => c.severity === "INFO");
  return (
    <div>
      <div className={`verdict-banner ${verdict.toLowerCase()}`}>
        <span className="verdict-icon">{verdict === "PASS" ? "✓" : verdict === "WARN" ? "!" : "×"}</span>
        <div style={{ flex: 1 }}>
          <div className="verdict-title">
            {verdict === "PASS" ? "校验通过" : verdict === "WARN" ? "通过，但有警告" : "校验未通过"}
            {format ? (
              <Tag style={{ marginLeft: 10 }} color="default">
                {format === "jar" ? "jar 校验" : format}
              </Tag>
            ) : null}
          </div>
          <div className="verdict-sub">{summary}</div>
        </div>
        <div style={{ textAlign: "right", fontSize: 12 }}>
          <div style={{ color: SEVERITY_COLORS.ERROR }}>
            {errors.length} 错误 · <span style={{ color: SEVERITY_COLORS.WARN }}>{warnings.length} 警告</span>
          </div>
          <div className="faint">
            {passes.length} 通过 · {infos.length} 提示
          </div>
        </div>
      </div>

      {filename ? (
        <Descriptions size="small" column={2} style={{ marginBottom: 8 }}>
          <Descriptions.Item label="文件">{filename}</Descriptions.Item>
          <Descriptions.Item label="大小">{bytes(sizeBytes ?? 0)}</Descriptions.Item>
          <Descriptions.Item label="SHA-256" span={2}>
            <span className="mono">{sha256}</span>
          </Descriptions.Item>
        </Descriptions>
      ) : null}

      <Tabs
        items={[
          {
            key: "issues",
            label: `问题项 ${errors.length + warnings.length}`,
            children:
              errors.length + warnings.length === 0 ? (
                <p className="muted">没有任何错误或警告。</p>
              ) : (
                <div>
                  {[...errors, ...warnings].map((check) => (
                    <CheckRow key={check.code + check.title} check={check} />
                  ))}
                </div>
              ),
          },
          {
            key: "pass",
            label: `通过 ${passes.length}`,
            children: (
              <div>
                {passes.map((check) => (
                  <CheckRow key={check.code} check={check} />
                ))}
              </div>
            ),
          },
          {
            key: "info",
            label: `提示 ${infos.length}`,
            children: (
              <div>
                {infos.map((check) => (
                  <CheckRow key={check.code} check={check} />
                ))}
              </div>
            ),
          },
        ]}
        {...(showExtracted
          ? {
              tabBarExtraContent: null,
            }
          : {})}
      />

      {showExtracted ? <ExtractedPanel extracted={extracted} /> : null}
    </div>
  );
}

function CheckRow({ check }: { check: Check }) {
  return (
    <div className="check-row">
      <div style={{ paddingTop: 2 }}>
        <Badge color={SEVERITY_COLORS[check.severity]} />
      </div>
      <div className="check-body">
        <div className="check-title">
          {check.title} <span className="faint mono">{check.code}</span>
        </div>
        {check.detail ? <div className="check-detail">{check.detail}</div> : null}
        {check.hint ? <div className="check-hint">{check.hint}</div> : null}
      </div>
    </div>
  );
}

function ExtractedPanel({ extracted }: { extracted: Record<string, unknown> }) {
  const asList = (value: unknown) => (Array.isArray(value) ? value.map(String) : []);
  const maven = (extracted.maven ?? {}) as Record<string, unknown>;
  return (
    <div className="card" style={{ background: "var(--surface)", border: 0, marginTop: 8 }}>
      <h4 className="card-title">从 jar 中提取的元数据</h4>
      <Descriptions size="small" column={2} colon={false}>
        <Descriptions.Item label="plugin.name">{String(extracted.pluginName ?? "—")}</Descriptions.Item>
        <Descriptions.Item label="plugin.version">{String(extracted.version ?? "—")}</Descriptions.Item>
        <Descriptions.Item label="plugin.apiVersion">{String(extracted.apiVersion ?? "—")}</Descriptions.Item>
        <Descriptions.Item label="minimumAgentVersion">
          {String(extracted.minimumAgentVersion ?? "—")}
        </Descriptions.Item>
        <Descriptions.Item label="buildTool">{String(extracted.buildTool ?? "—")}</Descriptions.Item>
        <Descriptions.Item label="java target">{String(extracted.javaTarget ?? "—")}</Descriptions.Item>
        <Descriptions.Item label="capabilities" span={2}>
          <div className="tag-cloud">
            {asList(extracted.capabilities).map((v) => (
              <Tag key={v} className="mono wrap-tag">
                {v}
              </Tag>
            ))}
            {asList(extracted.capabilities).length === 0 ? "—" : null}
          </div>
        </Descriptions.Item>
        <Descriptions.Item label="service classes" span={2}>
          <div className="tag-cloud">
            {asList(extracted.serviceClasses).map((v) => (
              <Tag key={v} className="mono wrap-tag">
                {v}
              </Tag>
            ))}
            {asList(extracted.serviceClasses).length === 0 ? "—" : null}
          </div>
        </Descriptions.Item>
        <Descriptions.Item label="depends" span={2}>
          {asList(extracted.depends).join(", ") || "—"}
        </Descriptions.Item>
        <Descriptions.Item label="requires" span={2}>
          {asList(extracted.requires).join(", ") || "—"}
        </Descriptions.Item>
        <Descriptions.Item label="maven" span={2}>
          <span className="mono">
            {[maven.groupId, maven.artifactId, maven.version].filter(Boolean).join(":") || "—"}
          </span>
        </Descriptions.Item>
      </Descriptions>
    </div>
  );
}

export function VersionDetailDrawer({
  version,
  pluginName,
  open,
  onClose,
  onPublish,
  onYank,
  onRecheck,
  canWrite,
  checks,
  loadingChecks,
}: {
  version: PluginVersionView | null;
  pluginName: string;
  open: boolean;
  onClose: () => void;
  onPublish: () => void;
  onYank: () => void;
  onRecheck: () => void;
  canWrite: boolean;
  checks: { verdict: "PASS" | "WARN" | "FAIL"; summary: string; format: string; checks: Check[]; extracted: Record<string, unknown> } | null;
  loadingChecks: boolean;
}) {
  return (
    <Drawer
      title={
        version ? (
          <span>
            <span className="mono">{pluginName}:{version.version}</span>{" "}
            <StatusTag value={version.status} /> <StatusTag value={version.verification} />
          </span>
        ) : (
          "版本详情"
        )
      }
      width={760}
      open={open}
      onClose={onClose}
      destroyOnHidden
      extra={
        version && canWrite ? (
          <div style={{ display: "flex", gap: 8 }}>
            {version.status === "DRAFT" ? (
              <Button type="primary" onClick={onPublish}>
                发布
              </Button>
            ) : null}
            {version.status === "PUBLISHED" ? (
              <Button danger onClick={onYank}>
                撤回
              </Button>
            ) : null}
            <Button onClick={onRecheck}>重新校验</Button>
          </div>
        ) : null
      }
    >
      {!version ? (
        <Spin />
      ) : (
        <>
          <Descriptions size="small" column={2} style={{ marginBottom: 12 }}>
            <Descriptions.Item label="状态">
              <StatusTag value={version.status} />
            </Descriptions.Item>
            <Descriptions.Item label="通道">
              <StatusTag value={version.channel} />
            </Descriptions.Item>
            <Descriptions.Item label="apiVersion">{version.apiVersion ?? "—"}</Descriptions.Item>
            <Descriptions.Item label="minimumAgentVersion">{version.minimumAgentVersion ?? "—"}</Descriptions.Item>
            <Descriptions.Item label="JDK 目标">{version.javaTarget ?? "—"}</Descriptions.Item>
            <Descriptions.Item label="构建工具">{version.buildTool ?? "—"}</Descriptions.Item>
            <Descriptions.Item label="创建时间">{fullTime(version.createdAt)}</Descriptions.Item>
            <Descriptions.Item label="发布时间">{version.publishedAt ? fullTime(version.publishedAt) : "—"}</Descriptions.Item>
            <Descriptions.Item label="发布人">{version.createdBy}</Descriptions.Item>
            <Descriptions.Item label="来源">
              {version.sourceUrl ? (
                <a href={version.sourceUrl} target="_blank" rel="noreferrer" className="mono" style={{ fontSize: 12 }}>
                  {version.sourceUrl}
                </a>
              ) : (
                "—"
              )}
            </Descriptions.Item>
            <Descriptions.Item label="ref">{version.sourceRef ?? "—"}</Descriptions.Item>
            <Descriptions.Item label="文件大小">{bytes(version.sizeBytes)}</Descriptions.Item>
          </Descriptions>
          {version.depends.length || version.requires.length ? (
            <div style={{ marginBottom: 12 }}>
              {version.depends.length ? (
                <div style={{ marginBottom: 4 }}>
                  <span className="faint" style={{ fontSize: 12 }}>
                    depends:{" "}
                  </span>
                  {version.depends.map((d) => (
                    <Tag key={d} className="mono">
                      {d}
                    </Tag>
                  ))}
                </div>
              ) : null}
              {version.requires.length ? (
                <div>
                  <span className="faint" style={{ fontSize: 12 }}>
                    requires:{" "}
                  </span>
                  {version.requires.map((d) => (
                    <Tag key={d} className="mono">
                      {d}
                    </Tag>
                  ))}
                </div>
              ) : null}
            </div>
          ) : null}
          {version.capabilities.length ? (
            <div style={{ marginBottom: 12 }}>
              <span className="faint" style={{ fontSize: 12 }}>
                capabilities:{" "}
              </span>
              {version.capabilities.map((c) => (
                <Tag key={c} className="mono">
                  {c}
                </Tag>
              ))}
            </div>
          ) : null}
          {version.releaseNotes ? (
            <div style={{ marginBottom: 12 }}>
              <h4 className="card-title">发布说明</h4>
              <p style={{ whiteSpace: "pre-wrap", lineHeight: 1.7 }}>{version.releaseNotes}</p>
            </div>
          ) : null}
          <CopyField label="SHA-256" value={version.checksumSha256} />
          <CopyField label="下载地址" value={`/api/versions/${version.id}/download`} />

          <h4 className="card-title" style={{ marginTop: 20 }}>
            校验报告
          </h4>
          {loadingChecks ? (
            <Spin />
          ) : checks ? (
            <VerificationCard
              verdict={checks.verdict}
              summary={checks.summary}
              format={checks.format}
              checks={checks.checks}
              extracted={checks.extracted}
              sha256={version.checksumSha256}
              filename={version.artifactFilename}
              sizeBytes={version.sizeBytes}
            />
          ) : (
            <p className="muted">该版本没有保留校验报告（只可能来自早期手工录入的版本）。点右上角「重新校验」会按当前规则生成一份。</p>
          )}
        </>
      )}
    </Drawer>
  );
}

export function ConfirmModal({
  open,
  title,
  content,
  onOk,
  onCancel,
  danger,
  okText = "确认",
  confirmLoading,
}: {
  open: boolean;
  title: string;
  content: React.ReactNode;
  onOk: () => void;
  onCancel: () => void;
  danger?: boolean;
  okText?: string;
  confirmLoading?: boolean;
}) {
  return (
    <Modal open={open} title={title} onOk={onOk} onCancel={onCancel} okText={okText} okButtonProps={{ danger }} confirmLoading={confirmLoading}>
      {content}
    </Modal>
  );
}

export function VersionTimeline({ versions }: { versions: PluginVersionView[] }) {
  return (
    <Steps
      direction="vertical"
      size="small"
      items={versions.slice(0, 6).map((v) => ({
        title: (
          <span>
            <span className="mono">{v.version}</span> <StatusTag value={v.status} />
          </span>
        ),
        description: (
          <span className="muted" style={{ fontSize: 12 }}>
            {v.publishedAt ? `发布于 ${relativeTime(v.publishedAt)}` : `创建于 ${relativeTime(v.createdAt)}`} ·{" "}
            {shortHash(v.checksumSha256)}
          </span>
        ),
        status: v.status === "PUBLISHED" ? "finish" : v.status === "YANKED" ? "error" : "wait",
      }))}
    />
  );
}

