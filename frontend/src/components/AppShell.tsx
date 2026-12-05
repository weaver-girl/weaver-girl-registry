import { useState } from "react";
import { Link, Outlet, useLocation, useNavigate } from "react-router-dom";
import { Button, Dropdown, Tag } from "antd";
import {
  AppstoreOutlined,
  AuditOutlined,
  CloudUploadOutlined,
  DatabaseOutlined,
  ExperimentOutlined,
  HomeOutlined,
  LogoutOutlined,
  SettingOutlined,
  SwapOutlined,
  DeploymentUnitOutlined,
  MenuOutlined,
} from "@ant-design/icons";
import { useAuth } from "../lib/auth";
import { label } from "./StatusTags";

const NAV_GROUPS: { group: string; items: { to: string; label: string; icon: React.ReactNode }[] }[] = [
  {
    group: "总览",
    items: [
      { to: "/dashboard", label: "工作台", icon: <HomeOutlined /> },
      { to: "/catalog", label: "插件目录", icon: <AppstoreOutlined /> },
    ],
  },
  {
    group: "发布",
    items: [
      { to: "/publish", label: "发布版本", icon: <CloudUploadOutlined /> },
      { to: "/verify", label: "校验 jar", icon: <ExperimentOutlined /> },
      { to: "/plugins", label: "插件与版本", icon: <DeploymentUnitOutlined /> },
    ],
  },
  {
    group: "来源与部署",
    items: [
      { to: "/sources", label: "来源仓库", icon: <SwapOutlined /> },
      { to: "/sets", label: "部署清单", icon: <DatabaseOutlined /> },
    ],
  },
  {
    group: "治理",
    items: [
      { to: "/audit", label: "审计日志", icon: <AuditOutlined /> },
      { to: "/settings", label: "令牌与成员", icon: <SettingOutlined /> },
    ],
  },
];

export default function AppShell() {
  const { user, logout } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const [mobileOpen, setMobileOpen] = useState(false);

  const active = (to: string) => location.pathname === to || location.pathname.startsWith(to + "/");

  return (
    <div className="shell">
      {mobileOpen ? <div className="nav-scrim" onClick={() => setMobileOpen(false)} /> : null}
      <aside className={`sidebar${mobileOpen ? " open" : ""}`}>
        <Link to="/dashboard" className="brand">
          <span className="brand-mark">W</span>
          <span>
            <span className="brand-name">Weaver-Girl</span>
            <br />
            <span className="brand-sub">plugin registry</span>
          </span>
        </Link>
        <nav className="nav">
          {NAV_GROUPS.map((group) => (
            <div key={group.group}>
              <div className="nav-group">{group.group}</div>
              {group.items.map((item) => (
                <Link
                  key={item.to}
                  to={item.to}
                  className={`nav-item${active(item.to) ? " active" : ""}`}
                  onClick={() => setMobileOpen(false)}
                >
                  {item.icon}
                  {item.label}
                </Link>
              ))}
            </div>
          ))}
        </nav>
        <div className="sidebar-foot">
          <span>切面底座 · 插件生命周期</span>
          <a href="https://github.com/weaver-girl" target="_blank" rel="noreferrer">
            组织仓库 ↗
          </a>
        </div>
      </aside>

      <div className="main">
        <div className="topbar">
          <div className="topbar-left">
            <Button
              type="text"
              icon={<MenuOutlined />}
              className="mobile-toggle"
              aria-label="打开导航"
              onClick={() => setMobileOpen((open) => !open)}
            />
            <span className="crumb">
              Weaver-Girl Registry <span style={{ margin: "0 6px" }}>/</span>
              {crumbOf(location.pathname)}
            </span>
          </div>
          <div className="topbar-right">
            {user ? (
              <Dropdown
                menu={{
                  items: [
                    { key: "settings", icon: <SettingOutlined />, label: "账号与令牌", onClick: () => navigate("/settings") },
                    { type: "divider" },
                    {
                      key: "logout",
                      icon: <LogoutOutlined />,
                      label: "退出登录",
                      onClick: () => {
                        logout();
                        navigate("/login");
                      },
                    },
                  ],
                }}
              >
                <span className="user-chip">
                  <span className="brand-mark" style={{ width: 26, height: 26, flexBasis: 26, fontSize: 13 }}>
                    {(user.displayName || user.username).slice(0, 1).toUpperCase()}
                  </span>
                  <span>
                    <span style={{ fontSize: 13 }}>{user.displayName}</span>
                    <Tag style={{ marginLeft: 8 }} color={user.role === "ADMIN" ? "volcano" : "default"}>
                      {label(user.role)}
                    </Tag>
                  </span>
                </span>
              </Dropdown>
            ) : null}
          </div>
        </div>
        <main className="content">
          <Outlet />
        </main>
      </div>
    </div>
  );
}

function crumbOf(pathname: string): string {
  const parts = pathname.split("/").filter(Boolean);
  const names: Record<string, string> = {
    dashboard: "工作台",
    catalog: "插件目录",
    publish: "发布版本",
    verify: "校验 jar",
    plugins: "插件与版本",
    sources: "来源仓库",
    sets: "部署清单",
    audit: "审计日志",
    settings: "令牌与成员",
  };
  return parts.map((part) => names[part] ?? part).join(" / ");
}
