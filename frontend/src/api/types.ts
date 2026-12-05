/* API types mirror the backend DTOs. Keep field names in sync with the Java records. */

export type Role = "VIEWER" | "MAINTAINER" | "ADMIN";

export interface UserProfile {
  username: string;
  displayName: string;
  role: Role;
}

export interface PluginSummary {
  id: number;
  name: string;
  artifactName: string;
  displayName: string;
  description?: string;
  category: string;
  categoryLabel: string;
  ownerTeam?: string;
  homepage?: string;
  status: string;
  tags: string[];
  versionCount: number;
  publishedCount: number;
  latestVersion?: string;
  latestStatus?: string;
  latestVerification?: string;
  latestPublishedAt?: string;
}

export interface PluginVersionView {
  id: number;
  version: string;
  channel: string;
  status: string;
  verification: string;
  apiVersion?: string;
  minimumAgentVersion?: string;
  depends: string[];
  requires: string[];
  exports: string[];
  capabilities: string[];
  targetFrameworks: string[];
  checksumSha256?: string;
  sizeBytes: number;
  artifactFilename?: string;
  artifactId?: number;
  sourceId?: number;
  sourceUrl?: string;
  sourceRef?: string;
  releaseNotes?: string;
  buildTool?: string;
  javaTarget?: string;
  createdBy: string;
  publishedAt?: string;
  createdAt: string;
  yankedAt?: string;
}

export interface SourceBrief {
  id: number;
  url: string;
  provider: string;
  defaultRef?: string;
}

export interface PluginDetail {
  plugin: PluginSummary;
  versions: PluginVersionView[];
  sources: SourceBrief[];
  latestVersion?: string;
  totalVersions: number;
  publishedVersions: number;
}

export type Severity = "ERROR" | "WARN" | "INFO" | "PASS";

export interface Check {
  code: string;
  severity: Severity;
  title: string;
  detail?: string;
  hint?: string;
}

export interface VerificationView {
  runId?: number;
  sha256?: string;
  sizeBytes?: number;
  filename?: string;
  verdict: "PASS" | "WARN" | "FAIL";
  format: string;
  summary: string;
  checks: Check[];
  extracted: Record<string, unknown>;
  errorCount: number;
}

export interface PageResponse<T> {
  items: T[];
  total: number;
  page: number;
  size: number;
}

export interface SourceView {
  id: number;
  pluginId?: number;
  pluginName?: string;
  url: string;
  provider: string;
  defaultRef?: string;
  subdirectory?: string;
  note?: string;
  lastSyncedAt?: string;
  lastSyncStatus?: string;
  lastSyncMessage?: string;
  createdAt: string;
}

export interface ReleaseInfo {
  tag: string;
  name?: string;
  publishedAt?: string;
  prerelease: boolean;
  draft: boolean;
  assets: { name: string; size: number; downloadUrl: string; contentType?: string }[];
}

export interface TagInfo {
  name: string;
  commitSha?: string;
}

export interface SyncResult {
  status: string;
  repo?: {
    fullName: string;
    description?: string;
    defaultBranch?: string;
    homepage?: string;
    pushedAt?: string;
    stars: number;
    language?: string;
    archived: boolean;
  };
  releases: ReleaseInfo[];
  tags: TagInfo[];
}

export interface SetItem {
  pluginName: string;
  version: string;
  reason?: string;
  sortOrder: number;
}

export interface PluginSet {
  id: number;
  slug: string;
  name: string;
  description?: string;
  owner: string;
  items: SetItem[];
  updatedAt: string;
}

export interface ManifestEntry {
  plugin: string;
  version: string;
  filename?: string;
  sizeBytes: number;
  sha256?: string;
  downloadUrl: string;
  apiVersion?: string;
  minimumAgentVersion?: string;
  depends: string[];
  requires: string[];
}

export interface Manifest {
  slug: string;
  name: string;
  description?: string;
  entries: ManifestEntry[];
  unresolved: string[];
}

export interface AuditEntry {
  id: number;
  actor: string;
  actorType: string;
  action: string;
  targetType: string;
  targetId?: string;
  targetLabel?: string;
  detail?: string;
  ip?: string;
  createdAt: string;
}

export interface Dashboard {
  plugins: number;
  activePlugins: number;
  versions: number;
  publishedVersions: number;
  draftVersions: number;
  yankedVersions: number;
  verificationWarnings: number;
  sources: number;
  pluginSets: number;
  eventsLast30Days: number;
  byCategory: Record<string, number>;
  byVerification: Record<string, number>;
  recentReleases: { plugin: string; version: string; publishedAt: string; verification: string; channel: string }[];
  staleSources: { id: number; url: string; lastSyncedAt: string; status: string }[];
}

export interface TokenView {
  id: number;
  name: string;
  prefix: string;
  scopes: string;
  lastUsedAt?: string;
  expiresAt?: string;
  revokedAt?: string;
  createdAt: string;
}

export interface UserView {
  id: number;
  username: string;
  displayName: string;
  role: Role;
  enabled: boolean;
}

export interface CatalogRow {
  name: string;
  artifact: string;
  displayName: string;
  description?: string;
  category: string;
  categoryLabel: string;
  ownerTeam?: string;
  homepage?: string;
  status: string;
  tags: string[];
  publishedVersions: number;
  latestVersion?: string;
  latestVerification?: string;
  apiVersion?: string;
  minimumAgentVersion?: string;
  checksumSha256?: string;
  downloadUrl?: string;
  targetFrameworks?: string[];
  capabilities?: string[];
  publishedAt?: string;
}

export interface CatalogResponse {
  total: number;
  page: number;
  size: number;
  items: CatalogRow[];
  categories: Record<string, number>;
}
