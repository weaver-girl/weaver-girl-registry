import { Empty, Typography } from "antd";

export function PageHeader({
  eyebrow,
  title,
  description,
  actions,
}: {
  eyebrow?: string;
  title: string;
  description?: string;
  actions?: React.ReactNode;
}) {
  return (
    <header className="page-header">
      <div className="page-header-text">
        {eyebrow ? <div className="eyebrow">{eyebrow}</div> : null}
        <Typography.Title level={2} className="page-title">
          {title}
        </Typography.Title>
        {description ? <p className="page-description">{description}</p> : null}
      </div>
      {actions ? <div className="page-header-actions">{actions}</div> : null}
    </header>
  );
}

export function EmptyState({ text }: { text: string }) {
  return (
    <div className="empty-state">
      <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description={text} />
    </div>
  );
}

export function CopyField({ label, value }: { label: string; value?: string }) {
  return (
    <div className="copy-field">
      <span className="copy-label">{label}</span>
      <Typography.Text copyable={value ? { text: value } : false} className="mono copy-value">
        {value || "—"}
      </Typography.Text>
    </div>
  );
}
