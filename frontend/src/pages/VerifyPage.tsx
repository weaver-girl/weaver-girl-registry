import { useState } from "react";
import { Alert, App, Button, Card, Upload } from "antd";
import { InboxOutlined, ExperimentOutlined } from "@ant-design/icons";
import { api, ApiError } from "../api/client";
import type { VerificationView } from "../api/types";
import { PageHeader } from "../components/PageHeader";
import { VerificationCard } from "../components/VerificationPanel";
import { errorMessage } from "../lib/auth";

/** Dry run: the same checks the publish gate applies, without creating a version. */
export default function VerifyPage() {
  const { message } = App.useApp();
  const [file, setFile] = useState<File | null>(null);
  const [fileKey, setFileKey] = useState(0);
  const [checking, setChecking] = useState(false);
  const [result, setResult] = useState<VerificationView | null>(null);
  const [error, setError] = useState<string | null>(null);

  const check = async (target: File | null = file) => {
    if (!target) {
      message.warning("先选择插件 jar");
      return;
    }
    setChecking(true);
    setError(null);
    try {
      const formData = new FormData();
      formData.append("file", target);
      setResult(await api.upload<VerificationView>("/api/verifications", formData));
    } catch (e) {
      if (e instanceof ApiError && e.payload && typeof e.payload === "object" && "verification" in e.payload) {
        setResult((e.payload as { verification: VerificationView }).verification);
      }
      setError(errorMessage(e));
    } finally {
      setChecking(false);
    }
  };

  return (
    <>
      <PageHeader
        eyebrow="Verify"
        title="校验 jar"
        description="在入库之前，用与发布入口完全相同的规则检查 jar：契约版本、agent 版本、依赖、内嵌底座类、ServiceLoader、版本格式。不会写入任何插件版本。"
      />

      <Card className="card" style={{ marginBottom: 16 }}>
        <Upload.Dragger
          key={fileKey}
          accept=".jar"
          maxCount={1}
          beforeUpload={(selected) => {
            // Local File from beforeUpload is enough: it carries the reader the upload needs.
            setFile(selected);
            return false;
          }}
          onRemove={() => {
            setFile(null);
            setFileKey((key) => key + 1);
          }}
          style={{ background: "var(--surface)", borderColor: "var(--line-strong)" }}
        >
          <p style={{ fontSize: 30, color: "var(--accent)", margin: 0 }}>
            <InboxOutlined />
          </p>
          <p style={{ margin: "8px 0 2px" }}>拖入插件 jar，或点击选择</p>
          <p className="faint" style={{ fontSize: 12 }}>
            文件只在内存/临时目录里过一遍，不留副本
          </p>
        </Upload.Dragger>
        <div style={{ marginTop: 14 }}>
          <Button type="primary" icon={<ExperimentOutlined />} loading={checking} onClick={() => check()}>
            开始校验
          </Button>
        </div>
        {error ? <Alert type="error" message={error} showIcon style={{ marginTop: 12 }} /> : null}
      </Card>

      {result ? (
        <Card className="card">
          <VerificationCard
            verdict={result.verdict}
            summary={result.summary}
            format={result.format}
            checks={result.checks}
            extracted={result.extracted}
            sha256={result.sha256}
            filename={result.filename}
            sizeBytes={result.sizeBytes}
          />
          {result.verdict !== "FAIL" ? (
            <p className="muted" style={{ fontSize: 12.5, marginTop: 12 }}>
              这不是发布。去「发布版本」上传同一个文件，确认元数据后即可入库。
            </p>
          ) : null}
        </Card>
      ) : (
        <Card className="card" style={{ background: "var(--surface)", borderStyle: "dashed" }}>
          <h3 className="card-title">为什么先校验</h3>
          <p className="muted" style={{ lineHeight: 1.8, fontSize: 13 }}>
            加载器会拒绝契约更新、依赖缺失或版本非法的插件，但这些错误在运行期才显形，而且只出现在日志里。
            校验器把它们提前到发布前，并把「把 weaver-girl-api 打进插件 jar」这类<em>不会报错但会破坏类隔离</em>的问题也列为错误。
          </p>
        </Card>
      )}
    </>
  );
}
