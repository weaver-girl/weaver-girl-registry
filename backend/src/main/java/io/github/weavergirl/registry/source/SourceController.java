package io.github.weavergirl.registry.source;

import io.github.weavergirl.registry.common.ApiException;
import io.github.weavergirl.registry.github.GithubClient;
import io.github.weavergirl.registry.plugin.Plugin;
import io.github.weavergirl.registry.plugin.PluginRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sources")
public class SourceController {

  private final PluginSourceRepository sources;
  private final PluginRepository plugins;
  private final GithubClient github;

  public SourceController(
      PluginSourceRepository sources, PluginRepository plugins, GithubClient github) {
    this.sources = sources;
    this.plugins = plugins;
    this.github = github;
  }

  @GetMapping
  public List<SourceView> list() {
    return sources.findAll().stream().map(SourceView::of).toList();
  }

  @PostMapping
  public SourceView create(@Valid @RequestBody CreateSourceRequest request) {
    if (sources.findByUrl(request.getUrl().trim()).isPresent()) {
      throw ApiException.conflict("该仓库地址已登记");
    }
    PluginSource source = new PluginSource();
    source.setUrl(request.getUrl().trim());
    source.setProvider(request.getProvider() == null ? detectProvider(request.getUrl()) : request.getProvider());
    source.setDefaultRef(request.getDefaultRef());
    source.setSubdirectory(request.getSubdirectory());
    source.setNote(request.getNote());
    source.setCreatedBy(currentUser());
    if (request.getPluginId() != null) {
      source.setPlugin(plugins.findById(request.getPluginId()).orElseThrow(() -> ApiException.notFound("插件")));
    }
    return SourceView.of(sources.save(source));
  }

  @PatchMapping("/{id}")
  public SourceView update(@PathVariable Long id, @RequestBody UpdateSourceRequest request) {
    PluginSource source = sources.findById(id).orElseThrow(() -> ApiException.notFound("来源仓库"));
    if (request.getPluginId() != null) {
      source.setPlugin(plugins.findById(request.getPluginId()).orElse(null));
    }
    if (request.getDefaultRef() != null) {
      source.setDefaultRef(request.getDefaultRef());
    }
    if (request.getSubdirectory() != null) {
      source.setSubdirectory(request.getSubdirectory());
    }
    if (request.getNote() != null) {
      source.setNote(request.getNote());
    }
    return SourceView.of(sources.save(source));
  }

  @DeleteMapping("/{id}")
  public void delete(@PathVariable Long id) {
    sources.deleteById(id);
  }

  /** Fetches repository facts and tags from GitHub and stores the outcome. */
  @PostMapping("/{id}/sync")
  public SyncResult sync(@PathVariable Long id) {
    PluginSource source = sources.findById(id).orElseThrow(() -> ApiException.notFound("来源仓库"));
    String ownerRepo = GithubClient.ownerRepo(source.getUrl());
    if (ownerRepo == null) {
      throw ApiException.badRequest("只支持 GitHub 仓库地址，例如 https://github.com/weaver-girl/weaver-girl");
    }
    // Unauthenticated calls work for public repositories at GitHub's anonymous rate limit; only
    // report NO_TOKEN when the anonymous attempt actually fails.
    GithubClient.RepoInfo repo = github.repo(ownerRepo);
    source.setLastSyncedAt(Instant.now());
    if (repo == null) {
      boolean noToken = !github.hasToken();
      source.setLastSyncStatus(noToken ? SyncStatus.NO_TOKEN : SyncStatus.UNREACHABLE);
      source.setLastSyncMessage(
          noToken
              ? "未配置 GITHUB_TOKEN，匿名请求被拒绝或触发了限流；配置后重试"
              : "GitHub 未返回仓库信息（不存在、私有或网络不可达）");
      sources.save(source);
      return new SyncResult(source.getLastSyncStatus(), null, List.of(), List.of(), List.of());
    }
    var releases = github.releases(ownerRepo, 30);
    var tags = github.tags(ownerRepo, 50);
    source.setLastSyncStatus(SyncStatus.OK);
    source.setLastSyncMessage("默认分支 " + repo.defaultBranch() + "，最近推送 " + repo.pushedAt()
        + "；release " + releases.size() + "，tag " + tags.size());
    if (source.getDefaultRef() == null) {
      source.setDefaultRef(repo.defaultBranch());
    }
    sources.save(source);
    return new SyncResult(SyncStatus.OK, repo, releases, tags, List.of());
  }

  private static SourceProvider detectProvider(String url) {
    String lower = url.toLowerCase();
    if (lower.contains("github.com")) {
      return SourceProvider.GITHUB;
    }
    if (lower.contains("gitlab")) {
      return SourceProvider.GITLAB;
    }
    if (lower.contains("gitee.com")) {
      return SourceProvider.GITEE;
    }
    if (lower.contains("bitbucket")) {
      return SourceProvider.BITBUCKET;
    }
    return SourceProvider.OTHER;
  }

  private static String currentUser() {
    var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
    return auth == null ? "anonymous" : auth.getName();
  }

  public record SyncResult(
      SyncStatus status,
      GithubClient.RepoInfo repo,
      List<GithubClient.ReleaseInfo> releases,
      List<GithubClient.TagInfo> tags,
      List<String> assetNames) {}

  public record SourceView(
      Long id,
      Long pluginId,
      String pluginName,
      String url,
      String provider,
      String defaultRef,
      String subdirectory,
      String note,
      Instant lastSyncedAt,
      String lastSyncStatus,
      String lastSyncMessage,
      Instant createdAt) {
    static SourceView of(PluginSource source) {
      return new SourceView(
          source.getId(),
          source.getPlugin() == null ? null : source.getPlugin().getId(),
          source.getPlugin() == null ? null : source.getPlugin().getName(),
          source.getUrl(),
          source.getProvider().name(),
          source.getDefaultRef(),
          source.getSubdirectory(),
          source.getNote(),
          source.getLastSyncedAt(),
          source.getLastSyncStatus() == null ? null : source.getLastSyncStatus().name(),
          source.getLastSyncMessage(),
          source.getCreatedAt());
    }
  }

  public static class CreateSourceRequest {
    @NotBlank private String url;
    private SourceProvider provider;
    private String defaultRef;
    private String subdirectory;
    private String note;
    private Long pluginId;

    public String getUrl() {
      return url;
    }

    public void setUrl(String url) {
      this.url = url;
    }

    public SourceProvider getProvider() {
      return provider;
    }

    public void setProvider(SourceProvider provider) {
      this.provider = provider;
    }

    public String getDefaultRef() {
      return defaultRef;
    }

    public void setDefaultRef(String defaultRef) {
      this.defaultRef = defaultRef;
    }

    public String getSubdirectory() {
      return subdirectory;
    }

    public void setSubdirectory(String subdirectory) {
      this.subdirectory = subdirectory;
    }

    public String getNote() {
      return note;
    }

    public void setNote(String note) {
      this.note = note;
    }

    public Long getPluginId() {
      return pluginId;
    }

    public void setPluginId(Long pluginId) {
      this.pluginId = pluginId;
    }
  }

  public static class UpdateSourceRequest {
    private Long pluginId;
    private String defaultRef;
    private String subdirectory;
    private String note;

    public Long getPluginId() {
      return pluginId;
    }

    public void setPluginId(Long pluginId) {
      this.pluginId = pluginId;
    }

    public String getDefaultRef() {
      return defaultRef;
    }

    public void setDefaultRef(String defaultRef) {
      this.defaultRef = defaultRef;
    }

    public String getSubdirectory() {
      return subdirectory;
    }

    public void setSubdirectory(String subdirectory) {
      this.subdirectory = subdirectory;
    }

    public String getNote() {
      return note;
    }

    public void setNote(String note) {
      this.note = note;
    }
  }
}
