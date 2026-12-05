package io.github.weavergirl.registry.plugin;

import io.github.weavergirl.registry.common.ApiException;
import io.github.weavergirl.registry.common.PageResponse;
import io.github.weavergirl.registry.compat.Version;
import io.github.weavergirl.registry.source.PluginSource;
import io.github.weavergirl.registry.source.PluginSourceRepository;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/plugins")
public class PluginController {

  private final PluginRepository plugins;
  private final PluginVersionRepository versions;
  private final PluginSourceRepository sources;

  public PluginController(
      PluginRepository plugins, PluginVersionRepository versions, PluginSourceRepository sources) {
    this.plugins = plugins;
    this.versions = versions;
    this.sources = sources;
  }

  @GetMapping
  @Transactional(readOnly = true)
  public PageResponse<PluginSummary> list(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) PluginCategory category,
      @RequestParam(required = false) PluginStatus status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    Pageable pageable = PageRequest.of(page, Math.min(size, 100), org.springframework.data.domain.Sort.by("name"));
    Specification<Plugin> spec =
        (root, query, cb) -> {
          List<Predicate> predicates = new ArrayList<>();
          if (q != null && !q.isBlank()) {
            String like = "%" + q.trim().toLowerCase() + "%";
            predicates.add(
                cb.or(
                    cb.like(cb.lower(root.get("name")), like),
                    cb.like(cb.lower(root.get("displayName")), like),
                    cb.like(cb.lower(root.get("description")), like),
                    cb.like(cb.lower(root.get("tags")), like)));
          }
          if (category != null) {
            predicates.add(cb.equal(root.get("category"), category));
          }
          if (status != null) {
            predicates.add(cb.equal(root.get("status"), status));
          }
          return cb.and(predicates.toArray(Predicate[]::new));
        };
    return PageResponse.of(plugins.findAll(spec, pageable), this::summary);
  }

  @GetMapping("/{name}")
  @Transactional(readOnly = true)
  public PluginDetail detail(@PathVariable String name) {
    Plugin plugin = plugins.findByName(name).orElseThrow(() -> ApiException.notFound("插件"));
    List<PluginVersion> all = versions.findByPluginIdOrderByCreatedAtDesc(plugin.getId());
    all.sort(Comparator.comparing((PluginVersion v) -> Version.of(v.getVersion())).reversed());
    List<PluginSource> srcs = sources.findByPluginIdOrderByIdAsc(plugin.getId());
    PluginVersion latest = all.stream().filter(v -> v.getStatus() == VersionStatus.PUBLISHED).findFirst().orElse(null);
    return new PluginDetail(
        summary(plugin),
        all.stream().map(PluginVersionView::of).toList(),
        srcs.stream().map(SourceBrief::of).toList(),
        latest == null ? null : latest.getVersion(),
        all.size(),
        (long) all.stream().filter(v -> v.getStatus() == VersionStatus.PUBLISHED).count());
  }

  @PostMapping
  @Transactional
  public PluginSummary create(@Valid @RequestBody CreatePluginRequest request) {
    if (plugins.existsByName(request.getName())) {
      throw ApiException.conflict("插件名已存在");
    }
    Plugin plugin = new Plugin();
    plugin.setName(request.getName());
    plugin.setArtifactName(
        request.getArtifactName() == null || request.getArtifactName().isBlank()
            ? "weaver-girl-plugin-" + request.getName()
            : request.getArtifactName());
    plugin.setDisplayName(
        request.getDisplayName() == null || request.getDisplayName().isBlank()
            ? request.getName()
            : request.getDisplayName());
    plugin.setDescription(request.getDescription());
    plugin.setCategory(request.getCategory() == null ? PluginCategory.OTHER : request.getCategory());
    plugin.setOwnerTeam(request.getOwnerTeam());
    plugin.setHomepage(request.getHomepage());
    plugin.setTags(request.getTags());
    plugin.setStatus(PluginStatus.ACTIVE);
    plugin.setCreatedBy(currentUser());
    return summary(plugins.save(plugin));
  }

  @PatchMapping("/{name}")
  public PluginSummary update(@PathVariable String name, @RequestBody UpdatePluginRequest request) {
    Plugin plugin = plugins.findByName(name).orElseThrow(() -> ApiException.notFound("插件"));
    if (request.getDisplayName() != null) {
      plugin.setDisplayName(request.getDisplayName());
    }
    if (request.getDescription() != null) {
      plugin.setDescription(request.getDescription());
    }
    if (request.getCategory() != null) {
      plugin.setCategory(request.getCategory());
    }
    if (request.getOwnerTeam() != null) {
      plugin.setOwnerTeam(request.getOwnerTeam());
    }
    if (request.getHomepage() != null) {
      plugin.setHomepage(request.getHomepage());
    }
    if (request.getTags() != null) {
      plugin.setTags(request.getTags());
    }
    if (request.getStatus() != null) {
      plugin.setStatus(request.getStatus());
    }
    if (request.getArtifactName() != null && !request.getArtifactName().isBlank()) {
      plugin.setArtifactName(request.getArtifactName());
    }
    return summary(plugins.save(plugin));
  }

  /** Deletes a plugin only when it has no versions; history is not silently discarded. */
  @DeleteMapping("/{name}")
  public void delete(@PathVariable String name) {
    Plugin plugin = plugins.findByName(name).orElseThrow(() -> ApiException.notFound("插件"));
    if (versions.countByPluginId(plugin.getId()) > 0) {
      throw ApiException.conflict("该插件已有版本记录，不能删除；请把状态改为 ARCHIVED");
    }
    plugins.delete(plugin);
  }

  private PluginSummary summary(Plugin plugin) {
    return PluginSummary.of(plugin, versions.findByPluginIdOrderByCreatedAtDesc(plugin.getId()));
  }

  private static String currentUser() {
    var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
    return auth == null ? "anonymous" : auth.getName();
  }

  public static class CreatePluginRequest {
    @NotBlank private String name;
    private String artifactName;
    private String displayName;
    private String description;
    private PluginCategory category;
    private String ownerTeam;
    private String homepage;
    private String tags;

    public String getName() {
      return name;
    }

    public void setName(String name) {
      this.name = name;
    }

    public String getArtifactName() {
      return artifactName;
    }

    public void setArtifactName(String artifactName) {
      this.artifactName = artifactName;
    }

    public String getDisplayName() {
      return displayName;
    }

    public void setDisplayName(String displayName) {
      this.displayName = displayName;
    }

    public String getDescription() {
      return description;
    }

    public void setDescription(String description) {
      this.description = description;
    }

    public PluginCategory getCategory() {
      return category;
    }

    public void setCategory(PluginCategory category) {
      this.category = category;
    }

    public String getOwnerTeam() {
      return ownerTeam;
    }

    public void setOwnerTeam(String ownerTeam) {
      this.ownerTeam = ownerTeam;
    }

    public String getHomepage() {
      return homepage;
    }

    public void setHomepage(String homepage) {
      this.homepage = homepage;
    }

    public String getTags() {
      return tags;
    }

    public void setTags(String tags) {
      this.tags = tags;
    }
  }

  public static class UpdatePluginRequest {
    private String displayName;
    private String description;
    private PluginCategory category;
    private String ownerTeam;
    private String homepage;
    private String tags;
    private PluginStatus status;
    private String artifactName;

    public String getDisplayName() {
      return displayName;
    }

    public void setDisplayName(String displayName) {
      this.displayName = displayName;
    }

    public String getDescription() {
      return description;
    }

    public void setDescription(String description) {
      this.description = description;
    }

    public PluginCategory getCategory() {
      return category;
    }

    public void setCategory(PluginCategory category) {
      this.category = category;
    }

    public String getOwnerTeam() {
      return ownerTeam;
    }

    public void setOwnerTeam(String ownerTeam) {
      this.ownerTeam = ownerTeam;
    }

    public String getHomepage() {
      return homepage;
    }

    public void setHomepage(String homepage) {
      this.homepage = homepage;
    }

    public String getTags() {
      return tags;
    }

    public void setTags(String tags) {
      this.tags = tags;
    }

    public PluginStatus getStatus() {
      return status;
    }

    public void setStatus(PluginStatus status) {
      this.status = status;
    }

    public String getArtifactName() {
      return artifactName;
    }

    public void setArtifactName(String artifactName) {
      this.artifactName = artifactName;
    }
  }

  public record PluginSummary(
      Long id,
      String name,
      String artifactName,
      String displayName,
      String description,
      String category,
      String categoryLabel,
      String ownerTeam,
      String homepage,
      String status,
      List<String> tags,
      long versionCount,
      long publishedCount,
      String latestVersion,
      String latestStatus,
      String latestVerification,
      java.time.Instant latestPublishedAt) {

    static PluginSummary of(Plugin plugin, List<PluginVersion> all) {
      PluginVersion latest =
          all.stream()
              .filter(v -> v.getStatus() == VersionStatus.PUBLISHED)
              .max(Comparator.comparing(v -> Version.of(v.getVersion())))
              .orElse(all.isEmpty() ? null : all.get(0));
      return new PluginSummary(
          plugin.getId(),
          plugin.getName(),
          plugin.getArtifactName(),
          plugin.getDisplayName(),
          plugin.getDescription(),
          plugin.getCategory().name(),
          plugin.getCategory().getLabel(),
          plugin.getOwnerTeam(),
          plugin.getHomepage(),
          plugin.getStatus().name(),
          splitTags(plugin.getTags()),
          all.size(),
          all.stream().filter(v -> v.getStatus() == VersionStatus.PUBLISHED).count(),
          latest == null ? null : latest.getVersion(),
          latest == null ? null : latest.getStatus().name(),
          latest == null ? null : latest.getVerificationStatus().name(),
          latest == null ? null : latest.getPublishedAt());
    }

    static List<String> splitTags(String tags) {
      if (tags == null || tags.isBlank()) {
        return List.of();
      }
      return java.util.Arrays.stream(tags.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }
  }

  public record PluginDetail(
      PluginSummary plugin,
      List<PluginVersionView> versions,
      List<SourceBrief> sources,
      String latestVersion,
      long totalVersions,
      long publishedVersions) {}

  public record SourceBrief(Long id, String url, String provider, String defaultRef) {
    static SourceBrief of(PluginSource source) {
      return new SourceBrief(
          source.getId(), source.getUrl(), source.getProvider().name(), source.getDefaultRef());
    }
  }

  /** Denormalised view of a release; checks are listed separately. */
  public record PluginVersionView(
      Long id,
      String version,
      String channel,
      String status,
      String verification,
      String apiVersion,
      String minimumAgentVersion,
      List<String> depends,
      List<String> requires,
      List<String> exports,
      List<String> capabilities,
      List<String> targetFrameworks,
      String checksumSha256,
      long sizeBytes,
      String artifactFilename,
      Long artifactId,
      Long sourceId,
      String sourceUrl,
      String sourceRef,
      String releaseNotes,
      String buildTool,
      String javaTarget,
      String createdBy,
      java.time.Instant publishedAt,
      java.time.Instant createdAt,
      java.time.Instant yankedAt) {

    static PluginVersionView of(PluginVersion v) {
      Map<String, Object> ignored = new LinkedHashMap<>();
      return new PluginVersionView(
          v.getId(),
          v.getVersion(),
          v.getChannel().name(),
          v.getStatus().name(),
          v.getVerificationStatus().name(),
          v.getApiVersion(),
          v.getMinimumAgentVersion(),
          io.github.weavergirl.registry.compat.PluginJarReader.splitCsv(v.getDepends()),
          io.github.weavergirl.registry.compat.PluginJarReader.splitCsv(v.getRequires()),
          io.github.weavergirl.registry.compat.PluginJarReader.splitCsv(v.getExports()),
          io.github.weavergirl.registry.compat.PluginJarReader.splitCsv(v.getCapabilities()),
          io.github.weavergirl.registry.compat.PluginJarReader.splitCsv(v.getTargetFrameworks()),
          v.getChecksumSha256(),
          v.getArtifact() == null ? 0 : v.getArtifact().getSizeBytes(),
          v.getArtifact() == null ? null : v.getArtifact().getFilename(),
          v.getArtifact() == null ? null : v.getArtifact().getId(),
          v.getSource() == null ? null : v.getSource().getId(),
          v.getSource() == null ? null : v.getSource().getUrl(),
          v.getSourceRef(),
          v.getReleaseNotes(),
          v.getBuildTool(),
          v.getJavaTarget(),
          v.getCreatedBy(),
          v.getPublishedAt(),
          v.getCreatedAt(),
          v.getYankedAt());
    }
  }
}
