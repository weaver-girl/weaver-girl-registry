package io.github.weavergirl.registry.dashboard;

import io.github.weavergirl.registry.audit.AuditLogRepository;
import io.github.weavergirl.registry.plugin.Plugin;
import io.github.weavergirl.registry.plugin.PluginCategory;
import io.github.weavergirl.registry.plugin.PluginRepository;
import io.github.weavergirl.registry.plugin.PluginVersion;
import io.github.weavergirl.registry.plugin.PluginVersionRepository;
import io.github.weavergirl.registry.plugin.VerificationStatus;
import io.github.weavergirl.registry.plugin.VersionStatus;
import io.github.weavergirl.registry.pluginset.PluginSetRepository;
import io.github.weavergirl.registry.source.PluginSource;
import io.github.weavergirl.registry.source.PluginSourceRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

  private final PluginRepository plugins;
  private final PluginVersionRepository versions;
  private final PluginSourceRepository sources;
  private final PluginSetRepository sets;
  private final AuditLogRepository audit;

  public DashboardController(
      PluginRepository plugins,
      PluginVersionRepository versions,
      PluginSourceRepository sources,
      PluginSetRepository sets,
      AuditLogRepository audit) {
    this.plugins = plugins;
    this.versions = versions;
    this.sources = sources;
    this.sets = sets;
    this.audit = audit;
  }

  @GetMapping
  @org.springframework.transaction.annotation.Transactional(readOnly = true)
  public Map<String, Object> overview() {
    List<Plugin> allPlugins = plugins.findAll();
    List<PluginVersion> allVersions = versions.findAll();
    long published = allVersions.stream().filter(v -> v.getStatus() == VersionStatus.PUBLISHED).count();
    long drafts = allVersions.stream().filter(v -> v.getStatus() == VersionStatus.DRAFT).count();
    long yanked = allVersions.stream().filter(v -> v.getStatus() == VersionStatus.YANKED).count();
    long warn = allVersions.stream().filter(v -> v.getVerificationStatus() == VerificationStatus.WARN).count();

    Map<String, Long> byCategory = new LinkedHashMap<>();
    for (PluginCategory category : PluginCategory.values()) {
      long count = allPlugins.stream().filter(p -> p.getCategory() == category).count();
      if (count > 0) {
        byCategory.put(category.getLabel(), count);
      }
    }
    Map<String, Long> byVerification =
        allVersions.stream()
            .collect(Collectors.groupingBy(v -> v.getVerificationStatus().name(), Collectors.counting()));

    Instant since = Instant.now().minus(30, ChronoUnit.DAYS);
    List<Map<String, Object>> recent = new ArrayList<>();
    allVersions.stream()
        .filter(v -> v.getPublishedAt() != null && v.getPublishedAt().isAfter(since))
        .sorted(Comparator.comparing(PluginVersion::getPublishedAt).reversed())
        .limit(8)
        .forEach(v -> recent.add(entry(v)));

    List<Map<String, Object>> staleSources = new ArrayList<>();
    for (PluginSource source : sources.findAll()) {
      Instant last = source.getLastSyncedAt();
      if (last == null || last.isBefore(Instant.now().minus(30, ChronoUnit.DAYS))) {
        staleSources.add(
            Map.of(
                "id", source.getId(),
                "url", source.getUrl(),
                "lastSyncedAt", last == null ? "" : last.toString(),
                "status", source.getLastSyncStatus() == null ? "NEVER" : source.getLastSyncStatus().name()));
      }
    }

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("plugins", allPlugins.size());
    result.put("activePlugins", allPlugins.stream().filter(p -> p.getStatus() == io.github.weavergirl.registry.plugin.PluginStatus.ACTIVE).count());
    result.put("versions", allVersions.size());
    result.put("publishedVersions", published);
    result.put("draftVersions", drafts);
    result.put("yankedVersions", yanked);
    result.put("verificationWarnings", warn);
    result.put("sources", sources.count());
    result.put("pluginSets", sets.count());
    result.put("eventsLast30Days", audit.countSince(since));
    result.put("byCategory", byCategory);
    result.put("byVerification", byVerification);
    result.put("recentReleases", recent);
    result.put("staleSources", staleSources);
    return result;
  }

  private static Map<String, Object> entry(PluginVersion version) {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("plugin", version.getPlugin().getName());
    map.put("version", version.getVersion());
    map.put("publishedAt", version.getPublishedAt() == null ? "" : version.getPublishedAt().toString());
    map.put("verification", version.getVerificationStatus().name());
    map.put("channel", version.getChannel().name());
    return map;
  }
}
