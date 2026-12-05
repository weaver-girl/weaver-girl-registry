import dayjs from "dayjs";

export function relativeTime(value?: string): string {
  if (!value) return "—";
  const then = dayjs(value);
  const seconds = dayjs().diff(then, "second");
  if (seconds < 60) return "刚刚";
  if (seconds < 3600) return `${Math.floor(seconds / 60)} 分钟前`;
  if (seconds < 86400) return `${Math.floor(seconds / 3600)} 小时前`;
  if (seconds < 86400 * 30) return `${Math.floor(seconds / 86400)} 天前`;
  return then.format("YYYY-MM-DD");
}

export function fullTime(value?: string): string {
  return value ? dayjs(value).format("YYYY-MM-DD HH:mm:ss") : "—";
}

export function bytes(size: number): string {
  if (!size) return "—";
  if (size < 1024) return `${size} B`;
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`;
  return `${(size / 1024 / 1024).toFixed(1)} MB`;
}

export function shortHash(value?: string): string {
  return value ? value.slice(0, 12) + "…" : "—";
}
