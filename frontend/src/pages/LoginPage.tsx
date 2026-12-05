import { useEffect, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { Alert, Button, Form, Input, Typography } from "antd";
import { useAuth } from "../lib/auth";

export default function LoginPage() {
  const { login, user } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const from = (location.state as { from?: string } | null)?.from ?? "/dashboard";

  // Redirect in an effect, not during render: navigating while rendering another component is
  // what React warns about.
  useEffect(() => {
    if (user) navigate(from, { replace: true });
  }, [user, from, navigate]);

  const submit = async (values: { username: string; password: string }) => {
    setSubmitting(true);
    setError(null);
    try {
      await login(values.username, values.password);
      navigate(from, { replace: true });
    } catch (e) {
      setError(e instanceof Error ? e.message : "登录失败");
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="login-shell">
      <section className="login-aside">
        <div>
          <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
            <span className="brand-mark" style={{ background: "#faf9f5", color: "#141413" }}>
              W
            </span>
            <span className="brand-sub" style={{ color: "#b0aea5" }}>
              weaver-girl registry
            </span>
          </div>
          <h1>
            切面底座的插件，
            <br />
            在一处发布、校验、交付。
          </h1>
          <p>
            Weaver-Girl 是 JVM 上的钩子底座，插件决定它能承载什么产品。这个平台管理插件的身份、版本与来源仓库，
            在入库前静态校验 jar 是否满足加载器契约，并把一组固定版本导出成可复现的部署清单。
          </p>
          <div className="login-points">
            <div className="login-point">
              <span className="dot" />
              <span>版本不可变：同一版本号的不同内容会被拒绝，撤回后不可恢复。</span>
            </div>
            <div className="login-point">
              <span className="dot" />
              <span>入库即校验：契约版本、agent 版本、依赖、内嵌底座类，逐项对照加载器规则。</span>
            </div>
            <div className="login-point">
              <span className="dot" />
              <span>部署清单：固定版本 + sha256 + 下载地址，随插随用。</span>
            </div>
          </div>
        </div>
        <div className="brand-sub" style={{ color: "#9c9a92" }}>
          MIT · weaver-girl.github.io
        </div>
      </section>

      <section className="login-main">
        <div className="login-card">
          <Typography.Title level={3} style={{ fontFamily: "var(--serif)", marginBottom: 6 }}>
            登录控制台
          </Typography.Title>
          <p className="muted" style={{ marginTop: 0, marginBottom: 24 }}>
            使用平台账号登录。首次部署时管理员账号由启动参数创建。
          </p>
          {error ? <Alert type="error" message={error} showIcon style={{ marginBottom: 16 }} /> : null}
          <Form layout="vertical" onFinish={submit} requiredMark={false} initialValues={{ username: "admin" }}>
            <Form.Item name="username" label="用户名" rules={[{ required: true, message: "请输入用户名" }]}>
              <Input size="large" autoComplete="username" placeholder="admin" />
            </Form.Item>
            <Form.Item name="password" label="密码" rules={[{ required: true, message: "请输入密码" }]}>
              <Input.Password size="large" autoComplete="current-password" />
            </Form.Item>
            <Button type="primary" htmlType="submit" size="large" block loading={submitting}>
              登录
            </Button>
          </Form>
          <p className="faint" style={{ fontSize: 12, marginTop: 20, lineHeight: 1.7 }}>
            只读账号可以看到全部内容但不能发布；维护者可以发布与管理版本；管理员额外管理成员与令牌。
          </p>
        </div>
      </section>
    </div>
  );
}
