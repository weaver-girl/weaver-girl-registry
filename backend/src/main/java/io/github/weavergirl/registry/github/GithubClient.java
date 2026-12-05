package io.github.weavergirl.registry.github;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.weavergirl.registry.config.RegistryProperties;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Read-only GitHub lookups used by source sync: repository facts, releases and tags. Works
 * unauthenticated at the anonymous rate limit; set {@code GITHUB_TOKEN} to raise it.
 */
@Slf4j
@Service
public class GithubClient {

  private final RegistryProperties properties;
  private final ObjectMapper objectMapper;
  private final HttpClient http =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();

  public GithubClient(RegistryProperties properties, ObjectMapper objectMapper) {
    this.properties = properties;
    this.objectMapper = objectMapper;
  }

  public boolean hasToken() {
    String token = properties.getGithub().getToken();
    return token != null && !token.isBlank();
  }

  /** Parses {@code https://github.com/owner/repo[.git]} into owner/repo, or null. */
  public static String ownerRepo(String url) {
    if (url == null) {
      return null;
    }
    String path = url.replaceFirst("^https?://", "");
    int slash = path.indexOf('/');
    if (slash < 0) {
      return null;
    }
    String host = path.substring(0, slash);
    if (!host.equalsIgnoreCase("github.com") && !host.equalsIgnoreCase("www.github.com")) {
      return null;
    }
    String rest = path.substring(slash + 1);
    rest = rest.replaceFirst("\\.git$", "");
    String[] parts = rest.split("/");
    if (parts.length < 2) {
      return null;
    }
    return parts[0] + "/" + parts[1];
  }

  public RepoInfo repo(String ownerRepo) {
    JsonNode node = get("/repos/" + ownerRepo);
    if (node == null) {
      return null;
    }
    return new RepoInfo(
        text(node, "full_name"),
        text(node, "description"),
        text(node, "default_branch"),
        text(node, "homepage"),
        text(node, "pushed_at"),
        node.path("stargazers_count").asInt(0),
        text(node, "language"),
        node.path("archived").asBoolean(false));
  }

  public List<ReleaseInfo> releases(String ownerRepo, int limit) {
    JsonNode node = get("/repos/" + ownerRepo + "/releases?per_page=" + limit);
    List<ReleaseInfo> out = new ArrayList<>();
    if (node == null || !node.isArray()) {
      return out;
    }
    for (JsonNode release : node) {
      List<AssetInfo> assets = new ArrayList<>();
      for (JsonNode asset : release.path("assets")) {
        assets.add(
            new AssetInfo(
                text(asset, "name"),
                asset.path("size").asLong(0),
                text(asset, "browser_download_url"),
                text(asset, "content_type")));
      }
      out.add(
          new ReleaseInfo(
              text(release, "tag_name"),
              text(release, "name"),
              text(release, "body"),
              text(release, "published_at"),
              release.path("prerelease").asBoolean(false),
              release.path("draft").asBoolean(false),
              assets));
    }
    return out;
  }

  public List<TagInfo> tags(String ownerRepo, int limit) {
    JsonNode node = get("/repos/" + ownerRepo + "/tags?per_page=" + limit);
    List<TagInfo> out = new ArrayList<>();
    if (node == null || !node.isArray()) {
      return out;
    }
    for (JsonNode tag : node) {
      out.add(new TagInfo(text(tag, "name"), text(tag.path("commit"), "sha")));
    }
    return out;
  }

  private JsonNode get(String path) {
    try {
      HttpRequest.Builder builder =
          HttpRequest.newBuilder(URI.create(properties.getGithub().getApiUrl() + path))
              .timeout(Duration.ofSeconds(10))
              .header("Accept", "application/vnd.github+json")
              .header("X-GitHub-Api-Version", "2022-11-28")
              .header("User-Agent", "weaver-girl-registry");
      if (hasToken()) {
        builder.header("Authorization", "Bearer " + properties.getGithub().getToken());
      }
      HttpResponse<String> response =
          http.send(builder.GET().build(), HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() == 404) {
        return null;
      }
      if (response.statusCode() >= 400) {
        log.warn("GitHub {} returned {}: {}", path, response.statusCode(), response.body());
        return null;
      }
      return objectMapper.readTree(response.body());
    } catch (Exception e) {
      log.warn("GitHub call {} failed: {}", path, e.getMessage());
      return null;
    }
  }

  private static String text(JsonNode node, String field) {
    JsonNode value = node.get(field);
    return value == null || value.isNull() ? null : value.asText();
  }

  public record RepoInfo(
      String fullName,
      String description,
      String defaultBranch,
      String homepage,
      String pushedAt,
      int stars,
      String language,
      boolean archived) {}

  public record ReleaseInfo(
      String tag,
      String name,
      String body,
      String publishedAt,
      boolean prerelease,
      boolean draft,
      List<AssetInfo> assets) {}

  public record AssetInfo(String name, long size, String downloadUrl, String contentType) {}

  public record TagInfo(String name, String commitSha) {}
}
