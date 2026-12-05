package io.github.weavergirl.registry.catalog;

import io.github.weavergirl.registry.common.ApiException;
import io.github.weavergirl.registry.plugin.Plugin;
import io.github.weavergirl.registry.plugin.PluginCategory;
import io.github.weavergirl.registry.plugin.PluginRepository;
import io.github.weavergirl.registry.plugin.PluginVersion;
import io.github.weavergirl.registry.plugin.PluginVersionRepository;
import io.github.weavergirl.registry.plugin.VersionStatus;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The read-only catalogue, the data behind the public directory and the console overview:
 * one row per plugin with its newest published release, filterable by category and framework.
 */
@RestController
@RequestMapping("/api/public/catalog")
public class PublicCatalogController {

  private final PluginRepository plugins;
  private final PluginVersionRepository versions;

  public PublicCatalogController(PluginRepository plugins, PluginVersionRepository versions) {
    this.plugins = plugins;
    this.versions = versions;
  }

  @GetMapping
  @org.springframework.transaction.annotation.Transactional(readOnly = true)
  public Map<String, Object> catalog(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) PluginCategory category,
      @RequestParam(required = false) String framework,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    List<Plugin> all =
        plugins.findAll().stream()
            .filter(p -> category == null || p.getCategory() == category)
            .filter(p -> q == null || q.isBlank() || matches(p, q))
            .sorted((a, b) -> a.getName().compareTo(b.getName()))
            .toList();
    List<Map<String, Object>> rows =
        all.stream()
            .map(this::row)
            .filter(row -> framework == null || framework.isBlank() || matchesFramework(row, framework))
            .skip((long) page * size)
            .limit(size)
            .toList();
    Map<String, Long> byCategory = new LinkedHashMap<>();
    for (PluginCategory value : PluginCategory.values()) {
      byCategory.put(value.name(), plugins.countByCategory(value));
    }
    return Map.of(
        "total", rows.size(),
        "page", page,
        "size", size,
        "items", rows,
        "categories", byCategory);
  }

  @GetMapping("/plugins/{name}")
  @org.springframework.transaction.annotation.Transactional(readOnly = true)
  public Map<String, Object> plugin(@PathVariable String name) {
    Plugin plugin = plugins.findByName(name).orElseThrow(() -> ApiException.notFound("插件"));
    Map<String, Object> row = row(plugin);
    row.put(
        "versions",
        versions.findByPluginIdOrderByCreatedAtDesc(plugin.getId()).stream()
            .map(v -> Map.of(
                "version", v.getVersion(),
                "status", v.getStatus().name(),
                "channel", v.getChannel().name(),
                "publishedAt", v.getPublishedAt() == null ? "" : v.getPublishedAt().toString()))
            .toList());
    return row;
  }

  private Map<String, Object> row(Plugin plugin) {
    List<PluginVersion> published =
        versions.findByPluginIdAndStatusOrderByCreatedAtDesc(plugin.getId(), VersionStatus.PUBLISHED);
    PluginVersion latest = null;
    for (PluginVersion version : published) {
      if (latest == null
          || io.github.weavergirl.registry.compat.Version.of(version.getVersion())
                  .compareTo(io.github.weavergirl.registry.compat.Version.of(latest.getVersion()))
              > 0) {
        latest = version;
      }
    }
    Map<String, Object> row = new LinkedHashMap<>();
    row.put("name", plugin.getName());
    row.put("artifact", plugin.getArtifactName());
    row.put("displayName", plugin.getDisplayName());
    row.put("description", plugin.getDescription());
    row.put("category", plugin.getCategory().name());
    row.put("categoryLabel", plugin.getCategory().getLabel());
    row.put("ownerTeam", plugin.getOwnerTeam());
    row.put("homepage", plugin.getHomepage());
    row.put("status", plugin.getStatus().name());
    row.put(
        "tags",
        plugin.getTags() == null
            ? List.of()
            : java.util.Arrays.stream(plugin.getTags().split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList());
    row.put("publishedVersions", published.size());
    if (latest != null) {
      row.put("latestVersion", latest.getVersion());
      row.put("latestVerification", latest.getVerificationStatus().name());
      row.put("apiVersion", latest.getApiVersion());
      row.put("minimumAgentVersion", latest.getMinimumAgentVersion());
      row.put("checksumSha256", latest.getChecksumSha256());
      row.put(
          "downloadUrl",
          "/api/public/plugins/" + plugin.getName() + "/" + latest.getVersion() + "/download");
      row.put(
          "targetFrameworks",
          io.github.weavergirl.registry.compat.PluginJarReader.splitCsv(latest.getTargetFrameworks()));
      row.put(
          "capabilities",
          io.github.weavergirl.registry.compat.PluginJarReader.splitCsv(latest.getCapabilities()));
      row.put("publishedAt", latest.getPublishedAt() == null ? null : latest.getPublishedAt().toString());
    }
    return row;
  }

  private static boolean matches(Plugin plugin, String q) {
    String needle = q.toLowerCase();
    return contains(plugin.getName(), needle)
        || contains(plugin.getDisplayName(), needle)
        || contains(plugin.getDescription(), needle)
        || contains(plugin.getTags(), needle);
  }

  private static boolean matchesFramework(Map<String, Object> row, String framework) {
    Object value = row.get("targetFrameworks");
    if (value instanceof List<?> list) {
      String needle = framework.toLowerCase();
      return list.stream().anyMatch(item -> String.valueOf(item).toLowerCase().contains(needle));
    }
    return false;
  }

  private static boolean contains(String value, String needle) {
    return value != null && value.toLowerCase().contains(needle);
  }
}
