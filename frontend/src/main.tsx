import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { BrowserRouter } from "react-router-dom";
import { App as AntApp, ConfigProvider } from "antd";
import zhCN from "antd/locale/zh_CN";
// antd 5 talks to React 16–18 directly; this patch installs the React 19 render hooks it needs.
import "@ant-design/v5-patch-for-react-19";
import App from "./App";
import { AuthProvider } from "./lib/auth";
import "antd/dist/reset.css";
import "./index.css";

const root = document.getElementById("root");
if (!root) throw new Error("root element missing");

createRoot(root).render(
  <StrictMode>
    <ConfigProvider
      locale={zhCN}
      theme={{
        token: {
          colorPrimary: "#a94c29",
          colorInfo: "#a94c29",
          colorLink: "#a94c29",
          colorText: "#141413",
          colorTextSecondary: "#5e5d59",
          colorBorder: "#d1cfc5",
          colorBorderSecondary: "#e8e6dc",
          colorBgContainer: "#ffffff",
          colorBgLayout: "#faf9f5",
          colorFillSecondary: "#f5f4ed",
          borderRadius: 8,
          fontSize: 14,
          fontFamily:
            '"Inter", "Helvetica Neue", -apple-system, BlinkMacSystemFont, "PingFang SC", "Noto Sans CJK SC", "Noto Sans SC", "Microsoft YaHei", sans-serif',
        },
        components: {
          Table: { headerBg: "#f5f4ed", headerColor: "#5e5d59" },
          Layout: { bodyBg: "#faf9f5" },
        },
      }}
    >
      <BrowserRouter basename={import.meta.env.BASE_URL}>
        <AntApp>
          <AuthProvider>
            <App />
          </AuthProvider>
        </AntApp>
      </BrowserRouter>
    </ConfigProvider>
  </StrictMode>,
);
