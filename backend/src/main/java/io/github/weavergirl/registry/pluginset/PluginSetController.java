package io.github.weavergirl.registry.pluginset;

import io.github.weavergirl.registry.audit.AuditService;
import io.github.weavergirl.registry.common.ApiException;
import io.github.weavergirl.registry.plugin.PluginVersion;
import io.github.weavergirl.registry.plugin.PluginVersionRepository;
import io.github.weavergirl.registry.plugin.VersionStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Plugin sets and the deployment manifests derived from them. Every generated manifest is
 * self-contained: pinned versions, checksums, download URLs and the transitive depends/requires,
 * so an installer does not need the registry API to work out what to download.
 */
@RestController
@RequestMapping("/api/sets")
public class PluginSetController {

  private final PluginSetRepository sets;
  private final PluginVersionRepository versions;
  private final AuditService audit;

  public PluginSetController(PluginSetRepository sets, PluginVersionRepository versions, AuditService audit) {
    this.sets = sets;
    this.versions = versions;
    this.audit = audit;
  }

  @GetMapping
  @Transactional(readOnly = true)
  public List<SetView> list() {
    return sets.findAll().stream().map(SetView::of).toList();
  }

  @GetMapping("/{slug}")
  @Transactional(readOnly = true)
  public SetView get(@PathVariable String slug) {
    return SetView.of(load(slug));
  }

  @PostMapping
  @Transactional
  public SetView create(@Valid @RequestBody CreateSetRequest request) {
    if (sets.existsBySlug(request.getSlug())) {
      throw ApiException.conflict("slug 已存在");
    }
    PluginSet set = new PluginSet();
    set.setSlug(request.getSlug());
    set.setName(request.getName());
    set.setDescription(request.getDescription());
    set.setOwner(currentUser());
    return SetView.of(sets.save(set));
  }

  @PatchMapping("/{slug}")
  @Transactional
  public SetView update(@PathVariable String slug, @RequestBody UpdateSetRequest request) {
    PluginSet set = load(slug);
    if (request.getName() != null) {
      set.setName(request.getName());
    }
    if (request.getDescription() != null) {
      set.setDescription(request.getDescription());
    }
    return SetView.of(sets.save(set));
  }

  @DeleteMapping("/{slug}")
  public void delete(@PathVariable String slug) {
    sets.delete(load(slug));
  }

  /** Pins one plugin version; re-pinning the same plugin bumps the version instead of duplicating. */
  @PutMapping("/{slug}/items")
  @Transactional
  public SetView putItem(@PathVariable String slug, @Valid @RequestBody ItemRequest request) {
    PluginSet set = load(slug);
    PluginVersion version =
        versions.findByPluginNameAndVersion(request.getPlugin(), request.getVersion())
            .orElseThrow(() -> ApiException.notFound("插件版本 " + request.getPlugin() + ":" + request.getVersion()));
    if (version.getStatus() != VersionStatus.PUBLISHED) {
      throw ApiException.badRequest("只能把已发布（PUBLISHED）的版本加入部署清单");
    }
    PluginSetItem item =
        set.getItems().stream()
            .filter(i -> i.getPluginName().equals(request.getPlugin()))
            .findFirst()
            .orElseGet(() -> {
              PluginSetItem created = new PluginSetItem();
              created.setSet(set);
              created.setPluginName(request.getPlugin());
              created.setSortOrder(set.getItems().size());
              set.getItems().add(created);
              return created;
            });
    item.setVersion(request.getVersion());
    if (request.getReason() != null) {
      item.setReason(request.getReason());
    }
    sets.save(set);
    audit.record("SET_ITEM_PUT", "PLUGIN_SET", set.getId(), set.getSlug(),
        Map.of("plugin", request.getPlugin(), "version", request.getVersion()));
    return SetView.of(set);
  }

  @DeleteMapping("/{slug}/items/{plugin}")
  @Transactional
  public SetView removeItem(@PathVariable String slug, @PathVariable String plugin) {
    PluginSet set = load(slug);
    boolean removed = set.getItems().removeIf(i -> i.getPluginName().equals(plugin));
    if (!removed) {
      throw ApiException.notFound("清单项");
    }
    sets.save(set);
    return SetView.of(set);
  }

  /** Resolves the pinned set into a deployable manifest, following depends/requires. */
  @GetMapping("/{slug}/manifest")
  @Transactional(readOnly = true)
  public Manifest getManifest(@PathVariable String slug) {
    return manifest(load(slug));
  }

  @GetMapping("/{slug}/manifest.yaml")
  @Transactional(readOnly = true)
  public String getManifestYaml(@PathVariable String slug) {
    return ManifestWriter.yaml(manifest(load(slug)));
  }

  private Manifest manifest(PluginSet set) {
    List<ManifestEntry> entries = new ArrayList<>();
    Set<String> visited = new LinkedHashSet<>();
    List<String> unresolved = new ArrayList<>();
    for (PluginSetItem item : set.getItems()) {
      resolve(set, item.getPluginName(), item.getVersion(), visited, unresolved, entries);
    }
    return new Manifest(set.getSlug(), set.getName(), set.getDescription(), entries, unresolved);
  }

  private void resolve(
      PluginSet set,
      String pluginName,
      String pinnedVersion,
      Set<String> visited,
      List<String> unresolved,
      List<ManifestEntry> entries) {
    String key = pluginName + ":" + pinnedVersion;
    if (!visited.add(key)) {
      return;
    }
    var found = versions.findByPluginNameAndVersion(pluginName, pinnedVersion);
    if (found.isEmpty() || found.get().getStatus() != VersionStatus.PUBLISHED) {
      unresolved.add(key);
      return;
    }
    PluginVersion version = found.get();
    entries.add(ManifestEntry.of(version));
    List<String> dependencies = new ArrayList<>();
    dependencies.addAll(split(version.getDepends()));
    dependencies.addAll(split(version.getRequires()));
    for (String dependency : dependencies) {
      // A dependency already pinned by the set is resolved at that pin; otherwise it resolves to
      // the newest published version, which the manifest names explicitly so it stays reproducible.
      String pinned = pinnedVersionOf(set, dependency);
      var dependencyVersion =
          pinned != null
              ? versions.findByPluginNameAndVersion(dependency, pinned)
              : latestPublished(dependency);
      if (dependencyVersion.isEmpty() || dependencyVersion.get().getStatus() != VersionStatus.PUBLISHED) {
        unresolved.add(pinned == null ? dependency : dependency + ":" + pinned);
        continue;
      }
      resolve(set, dependency, dependencyVersion.get().getVersion(), visited, unresolved, entries);
    }
  }

  private static String pinnedVersionOf(PluginSet set, String pluginName) {
    return set.getItems().stream()
        .filter(i -> i.getPluginName().equals(pluginName))
        .map(PluginSetItem::getVersion)
        .findFirst()
        .orElse(null);
  }

  private java.util.Optional<PluginVersion> latestPublished(String pluginName) {
    return versions.findByPluginName(pluginName).stream()
        .filter(v -> v.getStatus() == VersionStatus.PUBLISHED)
        .max(java.util.Comparator.comparing(v -> io.github.weavergirl.registry.compat.Version.of(v.getVersion())));
  }

  private static List<String> split(String csv) {
    return io.github.weavergirl.registry.compat.PluginJarReader.splitCsv(csv);
  }

  private PluginSet load(String slug) {
    return sets.findBySlug(slug).orElseThrow(() -> ApiException.notFound("插件集 " + slug));
  }

  private static String currentUser() {
    var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
    return auth == null ? "anonymous" : auth.getName();
  }

  public record SetView(
      Long id,
      String slug,
      String name,
      String description,
      String owner,
      List<ItemView> items,
      java.time.Instant updatedAt) {
    static SetView of(PluginSet set) {
      return new SetView(
          set.getId(),
          set.getSlug(),
          set.getName(),
          set.getDescription(),
          set.getOwner(),
          set.getItems().stream()
              .map(i -> new ItemView(i.getPluginName(), i.getVersion(), i.getReason(), i.getSortOrder()))
              .toList(),
          set.getUpdatedAt());
    }
  }

  public record ItemView(String pluginName, String version, String reason, int sortOrder) {}

  public record ManifestEntry(
      String plugin,
      String version,
      String filename,
      long sizeBytes,
      String sha256,
      String downloadUrl,
      String apiVersion,
      String minimumAgentVersion,
      List<String> depends,
      List<String> requires) {
    static ManifestEntry of(PluginVersion version) {
      var artifact = version.getArtifact();
      return new ManifestEntry(
          version.getPlugin().getName(),
          version.getVersion(),
          artifact == null ? null : artifact.getFilename(),
          artifact == null ? 0 : artifact.getSizeBytes(),
          version.getChecksumSha256(),
          "/api/public/plugins/" + version.getPlugin().getName() + "/" + version.getVersion() + "/download",
          version.getApiVersion(),
          version.getMinimumAgentVersion(),
          io.github.weavergirl.registry.compat.PluginJarReader.splitCsv(version.getDepends()),
          io.github.weavergirl.registry.compat.PluginJarReader.splitCsv(version.getRequires()));
    }
  }

  public record Manifest(
      String slug,
      String name,
      String description,
      List<ManifestEntry> entries,
      List<String> unresolved) {}

  public static class CreateSetRequest {
    @NotBlank private String slug;
    @NotBlank private String name;
    private String description;

    public String getSlug() {
      return slug;
    }

    public void setSlug(String slug) {
      this.slug = slug;
    }

    public String getName() {
      return name;
    }

    public void setName(String name) {
      this.name = name;
    }

    public String getDescription() {
      return description;
    }

    public void setDescription(String description) {
      this.description = description;
    }
  }

  public static class UpdateSetRequest {
    private String name;
    private String description;

    public String getName() {
      return name;
    }

    public void setName(String name) {
      this.name = name;
    }

    public String getDescription() {
      return description;
    }

    public void setDescription(String description) {
      this.description = description;
    }
  }

  public static class ItemRequest {
    @NotBlank private String plugin;
    @NotBlank private String version;
    private String reason;

    public String getPlugin() {
      return plugin;
    }

    public void setPlugin(String plugin) {
      this.plugin = plugin;
    }

    public String getVersion() {
      return version;
    }

    public void setVersion(String version) {
      this.version = version;
    }

    public String getReason() {
      return reason;
    }

    public void setReason(String reason) {
      this.reason = reason;
    }
  }
}
