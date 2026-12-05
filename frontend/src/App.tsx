import { Suspense, lazy } from "react";
import { Navigate, Route, Routes, useLocation } from "react-router-dom";
import { Spin } from "antd";
import { useAuth } from "./lib/auth";
import AppShell from "./components/AppShell";
import LoginPage from "./pages/LoginPage";

const DashboardPage = lazy(() => import("./pages/DashboardPage"));
const PluginsPage = lazy(() => import("./pages/PluginsPage"));
const PluginDetailPage = lazy(() => import("./pages/PluginDetailPage"));
const PublishPage = lazy(() => import("./pages/PublishPage"));
const VerifyPage = lazy(() => import("./pages/VerifyPage"));
const SourcesPage = lazy(() => import("./pages/SourcesPage"));
const SetsPage = lazy(() => import("./pages/SetsPage"));
const CatalogPage = lazy(() => import("./pages/CatalogPage"));
const AuditPage = lazy(() => import("./pages/AuditPage"));
const SettingsPage = lazy(() => import("./pages/SettingsPage"));

function RequireAuth({ children }: { children: React.ReactNode }) {
  const { user, loading } = useAuth();
  const location = useLocation();
  if (loading) {
    return (
      <div style={{ display: "grid", placeItems: "center", minHeight: "100vh" }}>
        <Spin />
      </div>
    );
  }
  if (!user) {
    return <Navigate to="/login" state={{ from: location.pathname }} replace />;
  }
  return <>{children}</>;
}

function Fallback() {
  return (
    <div style={{ display: "grid", placeItems: "center", padding: "120px 0" }}>
      <Spin />
    </div>
  );
}

export default function App() {
  return (
    <Suspense fallback={<Fallback />}>
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route
          path="/"
          element={
            <RequireAuth>
              <AppShell />
            </RequireAuth>
          }
        >
          <Route index element={<Navigate to="/dashboard" replace />} />
          <Route path="dashboard" element={<DashboardPage />} />
          <Route path="plugins" element={<PluginsPage />} />
          <Route path="plugins/:name" element={<PluginDetailPage />} />
          <Route path="publish" element={<PublishPage />} />
          <Route path="verify" element={<VerifyPage />} />
          <Route path="sources" element={<SourcesPage />} />
          <Route path="sets" element={<SetsPage />} />
          <Route path="catalog" element={<CatalogPage />} />
          <Route path="audit" element={<AuditPage />} />
          <Route path="settings" element={<SettingsPage />} />
        </Route>
        <Route path="*" element={<Navigate to="/dashboard" replace />} />
      </Routes>
    </Suspense>
  );
}
