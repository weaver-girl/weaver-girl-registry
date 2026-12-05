import { useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Alert,
  App,
  Button,
  Card,
  Checkbox,
  Form,
  Input,
  Select,
  Space,
  Steps,
  Switch,
  Tag,
  Upload,
  type UploadFile,
} from "antd";
import { InboxOutlined, CloudUploadOutlined, SafetyCertificateOutlined, RocketOutlined } from "@ant-design/icons";
import { api, ApiError } from "../api/client";
import type { VerificationView } from "../api/types";
import { PageHeader } from "../components/PageHeader";
import { VerificationCard } from "../components/VerificationPanel";
import { errorMessage } from "../lib/auth";

interface PublishResponse {
  version?: { id: number; version: string; status: string };
  plugin?: string;
  verification?: VerificationView;
}

export default function PublishPage() {
  const { message } = App.useApp();
  const navigate = useNavigate();
  const [form] = Form.useForm();
  const [fileList, setFileList] = useState<UploadFile[]>([]);
  const [rawFile, setRawFile] = useState<File | null>(null);
  const [step, setStep] = useState(0);
  const [checking, setChecking] = useState(false);
  const [publishing, setPublishing] = useState(false);
  const [checked, setChecked] = useState<VerificationView | null>(null);
  const [checkError, setCheckError] = useState<string | null>(null);
  const [result, setResult] = useState<PublishResponse | null>(null);

  const reset = () => {
    setFileList([]);
    setRawFile(null);
    setStep(0);
    setChecked(null);
    setCheckError(null);
    setResult(null);
    form.resetFields();
  };

  const runCheck = async () => {
    if (!rawFile) {
      message.warning("先选择插件 jar");
      return;
    }
    setChecking(true);
    setCheckError(null);
    try {
      const formData = new FormData();
      formData.append("file", rawFile);
      const view = await api.upload<VerificationView>("/api/verifications", formData);
      setChecked(view);
      setStep(1);
      // Prefill identity from the jar so the user confirms rather than retypes.
      const extracted = view.extracted as Record<string, unknown>;
      if (extracted.pluginName) form.setFieldValue("pluginName", extracted.pluginName);
      if (extracted.version) form.setFieldValue("version", extracted.version);
    } catch (e) {
      setCheckError(errorMessage(e));
    } finally {
      setChecking(false);
    }
  };

  const publish = async () => {
    if (!rawFile) return;
    const values = await form.validateFields();
    setPublishing(true);
    try {
      const formData = new FormData();
      formData.append("file", rawFile);
      for (const [key, value] of Object.entries(values)) {
        if (value !== undefined && value !== null && value !== "") formData.append(key, String(value));
      }
      formData.set("publish", values.publish ? "true" : "false");
      formData.set("allowWarnings", values.allowWarnings ? "true" : "false");
      const response = await api.upload<PublishResponse>("/api/versions", formData);
      setResult(response);
      setStep(2);
      message.success(values.publish ? "已发布" : "已保存为草稿");
    } catch (e) {
      if (e instanceof ApiError && e.payload) {
        const payload = e.payload as { verification?: VerificationView };
        if (payload.verification) {
          setChecked(payload.verification);
        }
      }
      setCheckError(errorMessage(e));
      message.error(errorMessage(e));
    } finally {
      setPublishing(false);
    }
  };

  return (
    <>
      <PageHeader
        eyebrow="Publish"
        title="发布插件版本"
        description="上传 jar，校验器先对照加载器规则检查一遍，再把它变成不可变的版本记录。同一版本号不能对应两份不同内容。"
        actions={<Button onClick={reset}>清空</Button>}
      />

      <Steps
        current={step}
        size="small"
        style={{ marginBottom: 20, maxWidth: 720 }}
        items={[
          { title: "选择 jar", icon: <InboxOutlined /> },
          { title: "校验并确认元数据", icon: <SafetyCertificateOutlined /> },
          { title: "入库", icon: <RocketOutlined /> },
        ]}
      />

      <div className="grid-2">
        <div>
          <Card className="card" style={{ marginBottom: 16 }}>
            <Upload.Dragger
              accept=".jar"
              maxCount={1}
              fileList={fileList}
              beforeUpload={(selected) => {
                setRawFile(selected);
                setFileList([
                  {
                    uid: selected.name,
                    name: selected.name,
                    size: selected.size,
                    status: "done",
                  } as UploadFile,
                ]);
                setChecked(null);
                setStep(0);
                return false;
              }}
              onRemove={() => {
                setRawFile(null);
                setFileList([]);
                setChecked(null);
                setStep(0);
              }}
              style={{ background: "var(--surface)", borderColor: "var(--line-strong)" }}
            >
              <p style={{ fontSize: 30, color: "var(--accent)", margin: 0 }}>
                <InboxOutlined />
              </p>
              <p style={{ margin: "8px 0 2px" }}>把插件 jar 拖到这里，或点击选择</p>
              <p className="faint" style={{ fontSize: 12 }}>
                接受 mvn package 生成的 target/*.jar；建议先在本页点「校验」看清问题
              </p>
            </Upload.Dragger>
            <div style={{ marginTop: 14, display: "flex", gap: 8 }}>
              <Button icon={<SafetyCertificateOutlined />} loading={checking} onClick={runCheck}>
                校验这个 jar
              </Button>
              {checked ? (
                <Tag color={checked.verdict === "PASS" ? "green" : checked.verdict === "WARN" ? "gold" : "red"}>
                  {checked.verdict}
                </Tag>
              ) : null}
            </div>
            {checkError ? <Alert type="error" message={checkError} showIcon style={{ marginTop: 12 }} /> : null}
          </Card>

          <Card className="card">
            <h3 className="card-title">发布信息</h3>
            <Form form={form} layout="vertical" requiredMark={false} initialValues={{ channel: "STABLE", publish: true, allowWarnings: false }}>
              <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 12 }}>
                <Form.Item name="pluginName" label="插件名" tooltip="发布后作为加载器匹配配置与依赖的键；从 jar 中自动读取">
                  <Input placeholder="jar 中的 plugin.name" />
                </Form.Item>
                <Form.Item name="version" label="版本号" tooltip="必须符合 semver；已存在的版本号不能重复发布">
                  <Input placeholder="1.2.0" />
                </Form.Item>
                <Form.Item name="channel" label="通道">
                  <Select
                    options={[
                      { label: "稳定版", value: "STABLE" },
                      { label: "预览版", value: "CANARY" },
                      { label: "LTS", value: "LTS" },
                    ]}
                  />
                </Form.Item>
                <Form.Item name="category" label="类别（首次发布生效）">
                  <Select
                    allowClear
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
              </div>
              <Form.Item name="releaseNotes" label="发布说明">
                <Input.TextArea rows={3} placeholder="这次改了什么；修复了哪个框架的钩子；是否需要更高的 agent 版本……" />
              </Form.Item>
              <Space size="large" wrap>
                <Form.Item name="publish" valuePropName="checked" noStyle>
                  <Checkbox>直接发布（不勾选则保存为草稿）</Checkbox>
                </Form.Item>
                <Form.Item name="allowWarnings" valuePropName="checked" noStyle>
                  <Checkbox>允许带警告发布（警告不是错误）</Checkbox>
                </Form.Item>
              </Space>
              <div style={{ marginTop: 18 }}>
                <Button
                  type="primary"
                  icon={<CloudUploadOutlined />}
                  loading={publishing}
                  onClick={publish}
                  disabled={!checked || checked.verdict === "FAIL"}
                >
                  提交
                </Button>
                {!checked ? <span className="faint" style={{ marginLeft: 12, fontSize: 12 }}>先校验一次</span> : null}
              </div>
            </Form>
          </Card>
        </div>

        <div>
          {result?.verification ? (
            <Card className="card" style={{ marginBottom: 16 }}>
              <h3 className="card-title">入库成功</h3>
              <p>
                <span className="mono">{result.plugin}</span> 的{" "}
                <span className="version-pill">{result.version?.version}</span> 已
                {result.version?.status === "PUBLISHED" ? "发布" : "保存为草稿"}。
              </p>
              <Space>
                <Button type="primary" onClick={() => navigate(`/plugins/${result.plugin}`)}>
                  查看插件
                </Button>
                <Button onClick={reset}>继续发布</Button>
              </Space>
            </Card>
          ) : null}

          {checked ? (
            <Card className="card">
              <h3 className="card-title">校验结果</h3>
              <VerificationCard
                verdict={checked.verdict}
                summary={checked.summary}
                format={checked.format}
                checks={checked.checks}
                extracted={checked.extracted}
                sha256={checked.sha256}
                filename={checked.filename}
                sizeBytes={checked.sizeBytes}
              />
            </Card>
          ) : (
            <Card className="card" style={{ background: "var(--surface)", borderStyle: "dashed" }}>
              <h3 className="card-title">入库前会检查什么</h3>
              <ul style={{ paddingLeft: 18, margin: 0, lineHeight: 2, color: "var(--muted)", fontSize: 13 }}>
                <li>jar 里是否带 META-INF/weaver-girl-plugin.properties 或 capabilities 清单</li>
                <li>plugin.apiVersion 是否高于平台支持的契约版本</li>
                <li>minimumAgentVersion 是否高于已发布的最新 agent</li>
                <li>是否把 weaver-girl-api / core / slf4j / byte-buddy 打进了 jar</li>
                <li>ServiceLoader 声明的类是否真的存在于 jar 内</li>
                <li>depends/requires 是否依赖了自身，版本号是否合法 semver</li>
              </ul>
            </Card>
          )}

          <Card className="card" style={{ marginTop: 16, background: "var(--dark)", border: 0 }}>
            <h3 className="card-title" style={{ color: "var(--dark-ink)" }}>
              用 CI 发布
            </h3>
            <div className="code-band" style={{ background: "transparent", padding: 0 }}>
              {`# 在控制台「令牌与成员」创建一个写权限令牌\ncurl -f -X POST ${window.location.origin}/api/versions \\\n  -H "Authorization: Bearer wgr_xxx_..." \\\n  -F file=@target/plugin-1.2.0.jar \\\n  -F publish=true -F allowWarnings=false`}
            </div>
            <p style={{ color: "var(--dark-2-ink)", fontSize: 12, marginBottom: 0, marginTop: 10 }}>
              CI 令牌按所有者角色授权，可选择只读或可写；写在仓库 secrets 里，不要提交。
            </p>
          </Card>
        </div>
      </div>

      <p className="faint" style={{ fontSize: 12, marginTop: 20 }}>
        校验报告会随版本保存在注册表里，可在插件详情中随时回看。
        <Switch size="small" style={{ display: "none" }} />
      </p>
    </>
  );
}
