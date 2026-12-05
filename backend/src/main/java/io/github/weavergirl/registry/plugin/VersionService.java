package io.github.weavergirl.registry.plugin;

import io.github.weavergirl.registry.artifact.Artifact;
import io.github.weavergirl.registry.artifact.ArtifactRepository;
import io.github.weavergirl.registry.artifact.ArtifactStorage;
import io.github.weavergirl.registry.audit.AuditService;
import io.github.weavergirl.registry.common.ApiException;
import io.github.weavergirl.registry.compat.Check;
import io.github.weavergirl.registry.compat.PluginJarReader;
import io.github.weavergirl.registry.compat.VerificationReport;
import io.github.weavergirl.registry.compat.VerificationRun;
import io.github.weavergirl.registry.compat.VerificationService;
import io.github.weavergirl.registry.compat.Version;
import io.github.weavergirl.registry.source.PluginSource;
import io.github.weavergirl.registry.source.PluginSourceRepository;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** The publish pipeline: verify, store, extract, record, publish. */
@Slf4j
@Service
public class VersionService {

  private final PluginRepository plugins;
  private final PluginVersionRepository versions;
  private final PluginSourceRepository sources;
  private final ArtifactRepository artifacts;
  private final ArtifactStorage storage;
  private final VerificationService verification;
  private final AuditService audit;

  public VersionService(
      PluginRepository plugins,
      PluginVersionRepository versions,
      PluginSourceRepository sources,
      ArtifactRepository artifacts,
      ArtifactStorage storage,
      VerificationService verification,
      AuditService audit) {
    this.plugins = plugins;
    this.versions = versions;
    this.sources = sources;
    this.artifacts = artifacts;
    this.storage = storage;
    this.verification = verification;
    this.audit = audit;
  }

  public record PublishRequest(
      byte[] content,
      String filename,
      String pluginName,
      String version,
      ReleaseChannel channel,
      Long sourceId,
      String sourceRef,
      String releaseNotes,
      boolean publish,
      boolean allowWarnings,
      String displayName,
      PluginCategory category,
      String ownerTeam,
      String homepage,
      String tags) {}

  @Transactional
  public PublishOutcome publish(PublishRequest request) throws IOException {
    return publish(request, false);
  }

  /**
   * @param seeded true for demo data: a duplicate is skipped instead of raised, so a restart of a
   *     development instance stays idempotent.
   */
  @Transactional
  public PublishOutcome publish(PublishRequest request, boolean seeded) throws IOException {
    if (request.content() == null || request.content().length == 0) {
      throw ApiException.badRequest("请上传插件 jar");
    }
    Path temp = Files.createTempFile("registry-publish-", ".jar");
    try {
      Files.write(temp, request.content());
      VerificationReport report = verification.verify(temp);
      String sha256 = sha256(temp);

      if (VerificationReport.FAIL.equals(report.verdict())) {
        VerificationRun run = verification.persist(report, sha256);
        throw new PublishRejected(report, run.getId(), sha256);
      }
      if (VerificationReport.WARN.equals(report.verdict()) && !request.allowWarnings()) {
        VerificationRun run = verification.persist(report, sha256);
        throw new PublishRejected(report, run.getId(), sha256);
      }

      Map<String, Object> extracted = report.extracted();
      String jarPluginName = string(extracted.get("pluginName"));
      String resolvedName =
          firstNonBlank(request.pluginName(), jarPluginName, legacyName(extracted));
      if (resolvedName == null) {
        throw ApiException.badRequest("无法确定插件名：jar 未声明 plugin.name 或 capabilities，请在请求里指定 pluginName");
      }
      String resolvedVersion =
          firstNonBlank(request.version(), string(extracted.get("version")),
              request.filename() == null
                  ? null
                  : versionFromFilename(request.filename()));
      if (resolvedVersion == null) {
        throw ApiException.badRequest("无法确定版本号：jar 未声明 plugin.version，请在请求里指定 version");
      }
      if (!Version.isValid(resolvedVersion)) {
        throw ApiException.badRequest("版本号 " + resolvedVersion + " 不是合法的 semver");
      }

      Plugin plugin = resolvePlugin(resolvedName, request, extracted);
      Optional<PluginVersion> existing = versions.findByPluginIdAndVersion(plugin.getId(), resolvedVersion);
      if (existing.isPresent()) {
        if (seeded) {
          return new PublishOutcome(existing.get(), plugin, report, null);
        }
        PluginVersion v = existing.get();
        if (sha256.equals(v.getChecksumSha256())) {
          throw ApiException.conflict("同一 jar（sha256=" + sha256.substring(0, 12) + "…）已作为 " + plugin.getName() + ":" + resolvedVersion + " 发布过");
        }
        throw ApiException.conflict(
            plugin.getName() + ":" + resolvedVersion + " 已存在且内容不同；已发布的版本不可覆盖，请提升版本号");
      }

      Artifact artifact = storeArtifact(temp, request.filename(), sha256, request.content().length);
      VerificationRun run = verification.persist(report, sha256);

      PluginVersion version = new PluginVersion();
      version.setPlugin(plugin);
      version.setVersion(resolvedVersion);
      version.setChannel(request.channel() == null ? ReleaseChannel.STABLE : request.channel());
      version.setArtifact(artifact);
      version.setVerificationRun(run);
      version.setVerificationStatus(VerificationStatus.valueOf(report.verdict()));
      version.setVerifiedAt(Instant.now());
      version.setChecksumSha256(sha256);
      version.setMetadataSource(MetadataSource.JAR);
      version.setCreatedBy(currentUser());
      version.setReleaseNotes(request.releaseNotes());
      version.setSourceRef(request.sourceRef());
      if (request.sourceId() != null) {
        PluginSource source = sources.findById(request.sourceId()).orElseThrow(() -> ApiException.notFound("来源仓库"));
        version.setSource(source);
      }
      applyExtracted(version, extracted);
      boolean publish = request.publish();
      version.setStatus(publish ? VersionStatus.PUBLISHED : VersionStatus.DRAFT);
      if (publish) {
        version.setPublishedAt(Instant.now());
      }
      version = versions.save(version);

      // A first publish may attach the source to the plugin so the profile shows where it lives.
      if (request.sourceId() != null) {
        sources.findById(request.sourceId()).ifPresent(s -> {
          if (s.getPlugin() == null) {
            s.setPlugin(plugin);
            sources.save(s);
          }
        });
      }
      if (plugin.getDescription() == null || plugin.getDescription().isBlank()) {
        // No description yet: keep the profile useful without overwriting a curated one.
        plugin.setDisplayName(plugin.getDisplayName());
      }

      Map<String, Object> detail = new LinkedHashMap<>();
      detail.put("version", resolvedVersion);
      detail.put("verdict", report.verdict());
      detail.put("sha256", sha256.substring(0, 12));
      detail.put("status", version.getStatus());
      audit.record(publish ? "VERSION_PUBLISH" : "VERSION_DRAFT", "PLUGIN_VERSION", version.getId(),
          plugin.getName() + ":" + resolvedVersion, detail);
      return new PublishOutcome(version, plugin, report, run.getId());
    } finally {
      Files.deleteIfExists(temp);
    }
  }

  private Plugin resolvePlugin(String name, PublishRequest request, Map<String, Object> extracted) {
    return plugins.findByName(name).orElseGet(() -> {
      Plugin plugin = new Plugin();
      plugin.setName(name);
      plugin.setArtifactName(artifactNameFrom(extracted, name));
      plugin.setDisplayName(firstNonBlank(request.displayName(), name));
      plugin.setDescription(null);
      plugin.setCategory(request.category() == null ? guessCategory(name) : request.category());
      plugin.setOwnerTeam(request.ownerTeam());
      plugin.setHomepage(request.homepage());
      plugin.setTags(request.tags());
      plugin.setStatus(PluginStatus.ACTIVE);
      plugin.setCreatedBy(currentUser());
      return plugins.save(plugin);
    });
  }

  private static void applyExtracted(PluginVersion version, Map<String, Object> extracted) {
    version.setApiVersion(string(extracted.get("apiVersion")));
    version.setMinimumAgentVersion(string(extracted.get("minimumAgentVersion")));
    version.setDepends(PluginJarReader.joinCsv(stringList(extracted.get("depends"))));
    version.setRequires(PluginJarReader.joinCsv(stringList(extracted.get("requires"))));
    version.setExports(PluginJarReader.joinCsv(stringList(extracted.get("exports"))));
    version.setTargetFrameworks(PluginJarReader.joinCsv(stringList(extracted.get("targetFrameworks"))));
    version.setCapabilities(PluginJarReader.joinCsv(stringList(extracted.get("capabilities"))));
    version.setBuildTool(string(extracted.get("buildTool")));
    version.setJavaTarget(string(extracted.get("javaTarget")));
  }

  private Artifact storeArtifact(Path temp, String filename, String sha256, long size) throws IOException {
    return artifacts.findBySha256(sha256).orElseGet(() -> {
      try (InputStream in = Files.newInputStream(temp)) {
        ArtifactStorage.Stored stored = storage.store(in, filename == null ? "plugin.jar" : filename);
        Artifact artifact = new Artifact();
        artifact.setSha256(stored.sha256());
        artifact.setSizeBytes(stored.size());
        artifact.setFilename(stored.path().getFileName().toString());
        artifact.setContentType("application/java-archive");
        artifact.setStorageKey(stored.storageKey());
        artifact.setDownloads(0);
        artifact.setUploadedBy(currentUser());
        return artifacts.save(artifact);
      } catch (IOException e) {
        throw new IllegalStateException("保存制品失败: " + e.getMessage(), e);
      }
    });
  }

  @Transactional
  public PluginVersion update(Long versionId, UpdateVersionRequest request) {
    PluginVersion version = versions.findById(versionId).orElseThrow(() -> ApiException.notFound("版本"));
    if (version.getStatus() == VersionStatus.YANKED) {
      throw ApiException.badRequest("已撤回的版本不能再修改");
    }
    if (request.releaseNotes() != null) {
      version.setReleaseNotes(request.releaseNotes());
    }
    if (request.channel() != null) {
      version.setChannel(request.channel());
    }
    if (request.sourceId() != null) {
      version.setSource(sources.findById(request.sourceId()).orElse(null));
    }
    if (request.sourceRef() != null) {
      version.setSourceRef(request.sourceRef());
    }
    version = versions.save(version);
    audit.record("VERSION_UPDATE", "PLUGIN_VERSION", version.getId(),
        version.getPlugin().getName() + ":" + version.getVersion(), Map.of());
    return version;
  }

  @Transactional
  public PluginVersion changeStatus(Long versionId, VersionStatus target) {
    PluginVersion version = versions.findById(versionId).orElseThrow(() -> ApiException.notFound("版本"));
    VersionStatus current = version.getStatus();
    if (current == target) {
      return version;
    }
    if (current == VersionStatus.YANKED) {
      throw ApiException.badRequest("已撤回的版本不能恢复；请发布新的版本号");
    }
    if (target == VersionStatus.PUBLISHED) {
      if (version.getVerificationStatus() == VerificationStatus.FAIL) {
        throw ApiException.badRequest("校验未通过的版本不能发布");
      }
      version.setPublishedAt(version.getPublishedAt() == null ? Instant.now() : version.getPublishedAt());
    }
    if (target == VersionStatus.YANKED) {
      version.setYankedAt(Instant.now());
      if (version.getArtifact() != null && versions.countPublishedByPlugin(version.getPlugin().getId()) <= 1) {
        // Withdrawing the last artifact also takes the blob off the download path.
        storage.quarantine(version.getArtifact().getStorageKey());
      }
    }
    version.setStatus(target);
    version = versions.save(version);
    audit.record("VERSION_" + target.name(), "PLUGIN_VERSION", version.getId(),
        version.getPlugin().getName() + ":" + version.getVersion(), Map.of("from", current.name()));
    return version;
  }

  @Transactional
  public PluginVersion attachSource(Long versionId, Long sourceId, String ref) {
    PluginVersion version = versions.findById(versionId).orElseThrow(() -> ApiException.notFound("版本"));
    version.setSource(sourceId == null ? null : sources.findById(sourceId).orElse(null));
    version.setSourceRef(ref);
    return versions.save(version);
  }

  public record PublishOutcome(PluginVersion version, Plugin plugin, VerificationReport report, Long runId) {}

  public record UpdateVersionRequest(String releaseNotes, ReleaseChannel channel, Long sourceId, String sourceRef) {}

  /** Carries the failed report so the API can return it alongside the 409. */
  @Slf4j
  public static class PublishRejected extends ApiException {
    private final VerificationReport report;
    private final Long runId;
    private final String sha256;

    public PublishRejected(VerificationReport report, Long runId, String sha256) {
      super(HttpStatus.CONFLICT, "VERIFICATION_FAILED", report.summary());
      this.report = report;
      this.runId = runId;
      this.sha256 = sha256;
    }

    public VerificationReport report() {
      return report;
    }

    public Long runId() {
      return runId;
    }

    public String sha256() {
      return sha256;
    }
  }

  // ---- helpers ---------------------------------------------------------------

  static String firstNonBlank(String... values) {
    for (String value : values) {
      if (value != null && !value.isBlank()) {
        return value.trim();
      }
    }
    return null;
  }

  static String legacyName(Map<String, Object> extracted) {
    Object name = extracted.get("pluginName");
    if (name != null) {
      return name.toString();
    }
    Object artifact = extracted.get("maven");
    if (artifact instanceof Map<?, ?> maven) {
      Object artifactId = maven.get("artifactId");
      if (artifactId != null) {
        String id = artifactId.toString();
        return id.replaceFirst("^weaver-girl-(plugin|runtime)-", "");
      }
    }
    return null;
  }

  static String versionFromFilename(String filename) {
    java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("-(\\d[0-9A-Za-z.\\-]*)\\.jar$").matcher(filename);
    return matcher.find() ? matcher.group(1) : null;
  }

  static String artifactNameFrom(Map<String, Object> extracted, String fallbackName) {
    Object maven = extracted.get("maven");
    if (maven instanceof Map<?, ?> map && map.get("artifactId") != null) {
      return map.get("artifactId").toString();
    }
    return "weaver-girl-plugin-" + fallbackName;
  }

  static PluginCategory guessCategory(String name) {
    String n = name.toLowerCase();
    if (n.contains("jdbc") || n.contains("mybatis") || n.contains("hibernate") || n.contains("mongo")
        || n.contains("redis") || n.contains("dbcp") || n.contains("druid")) {
      return PluginCategory.DATABASE;
    }
    if (n.contains("servlet") || n.contains("tomcat") || n.contains("jetty") || n.contains("springmvc")
        || n.contains("undertow") || n.contains("jaxrs")) {
      return PluginCategory.WEB;
    }
    if (n.contains("dubbo") || n.contains("grpc") || n.contains("feign") || n.contains("thrift")
        || n.contains("jaxws") || n.contains("resttemplate")) {
      return PluginCategory.RPC;
    }
    if (n.contains("kafka") || n.contains("rabbit") || n.contains("rocketmq") || n.contains("jms")
        || n.contains("pulsar")) {
      return PluginCategory.MESSAGING;
    }
    if (n.contains("taint") || n.contains("security") || n.contains("rasp")) {
      return PluginCategory.SECURITY;
    }
    if (n.contains("trace") || n.contains("metric") || n.contains("otlp") || n.contains("prometheus")
        || n.contains("logging") || n.contains("span")) {
      return PluginCategory.OBSERVABILITY;
    }
    if (n.startsWith("runtime-")) {
      return PluginCategory.RUNTIME;
    }
    return PluginCategory.OTHER;
  }

  private static String string(Object value) {
    return value == null ? null : value.toString();
  }

  @SuppressWarnings("unchecked")
  private static List<String> stringList(Object value) {
    if (value instanceof List<?> list) {
      return list.stream().map(String::valueOf).toList();
    }
    return List.of();
  }

  private static String sha256(Path path) throws IOException {
    return java.util.HexFormat.of().formatHex(ArtifactStorage.sha256().digest(Files.readAllBytes(path)));
  }

  private static String currentUser() {
    var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
    return auth == null ? "anonymous" : auth.getName();
  }

  public static Check summaryCheck(VerificationReport report) {
    return report.errors().isEmpty()
        ? Check.pass("SUMMARY", "校验通过", report.summary())
        : Check.error("SUMMARY", "校验未通过", report.summary(), null);
  }
}
