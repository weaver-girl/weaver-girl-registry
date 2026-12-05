import { Tag } from "antd";
import type { Severity } from "../api/types";

const STATUS_COLORS: Record<string, string> = {
  PUBLISHED: "green",
  DRAFT: "gold",
  YANKED: "default",
  ACTIVE: "green",
  DEPRECATED: "orange",
  ARCHIVED: "default",
  PASS: "green",
  WARN: "gold",
  FAIL: "red",
  NONE: "default",
  STABLE: "blue",
  CANARY: "purple",
  LTS: "cyan",
  OK: "green",
  UNREACHABLE: "red",
  NOT_FOUND: "red",
  NO_TOKEN: "gold",
  SKIPPED: "default",
  ERROR: "red",
  INFO: "blue",
};

const LABELS: Record<string, string> = {
  PUBLISHED: "已发布",
  DRAFT: "草稿",
  YANKED: "已撤回",
  ACTIVE: "活跃",
  DEPRECATED: "已弃用",
  ARCHIVED: "已归档",
  PASS: "通过",
  WARN: "警告",
  FAIL: "失败",
  NONE: "未校验",
  STABLE: "稳定版",
  CANARY: "预览版",
  LTS: "LTS",
  OK: "正常",
  UNREACHABLE: "不可达",
  NOT_FOUND: "不存在",
  NO_TOKEN: "无令牌",
  SKIPPED: "跳过",
  ERROR: "错误",
  INFO: "提示",
  MAINTAINER: "维护者",
  ADMIN: "管理员",
  VIEWER: "只读",
};

export function label(value?: string): string {
  if (!value) return "—";
  return LABELS[value] ?? value;
}

export function StatusTag({ value, text }: { value?: string; text?: string }) {
  if (!value) return <span className="muted">—</span>;
  return (
    <Tag color={STATUS_COLORS[value] ?? "default"} className="status-tag">
      {text ?? label(value)}
    </Tag>
  );
}

export function SeverityTag({ severity }: { severity: Severity }) {
  return <Tag color={STATUS_COLORS[severity] ?? "default"}>{label(severity)}</Tag>;
}

