package io.github.weavergirl.registry.plugin;

import io.github.weavergirl.registry.artifact.Artifact;
import io.github.weavergirl.registry.artifact.ArtifactRepository;
import io.github.weavergirl.registry.artifact.ArtifactStorage;
import io.github.weavergirl.registry.common.ApiException;
import io.github.weavergirl.registry.config.RegistryProperties;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.core.io.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Downloads. Public by design: a deployment manifest references a concrete version and its
 * checksum, and the file is a build artifact, not a secret. Counts are batched through Redis so a
 * mirror pulling on every boot does not write the database each time.
 */
@Controller
public class DownloadController {

  private static final String COUNTER_CACHE = "registry:download:";
  private static final String COUNTER_PREFIX = "registry:downloads:";

  private final PluginVersionRepository versions;
  private final ArtifactRepository artifacts;
  private final ArtifactStorage storage;
  private final StringRedisTemplate redis;

  public DownloadController(
      PluginVersionRepository versions,
      ArtifactRepository artifacts,
      ArtifactStorage storage,
      StringRedisTemplate redis) {
    this.versions = versions;
    this.artifacts = artifacts;
    this.storage = storage;
    this.redis = redis;
  }

  @GetMapping("/api/versions/{id}/download")
  @Transactional
  public ResponseEntity<Resource> downloadById(@PathVariable Long id) {
    PluginVersion version = versions.findById(id).orElseThrow(() -> ApiException.notFound("版本"));
    if (version.getStatus() != VersionStatus.PUBLISHED) {
      throw ApiException.forbidden("只有已发布的版本可以下载");
    }
    return serve(version);
  }

  @GetMapping("/api/public/plugins/{name}/{version}")
  public ResponseEntity<ClientVersionView> describe(@PathVariable String name, @PathVariable String version) {
    return ResponseEntity.ok(ClientVersionView.of(resolve(name, version)));
  }

  @GetMapping("/api/artifacts/{id}/content")
  @Transactional
  public ResponseEntity<Resource> downloadArtifact(@PathVariable Long id) {
    Artifact artifact = artifacts.findById(id).orElseThrow(() -> ApiException.notFound("制品"));
    Resource resource = storage.load(artifact.getStorageKey());
    count(artifact);
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + artifact.getFilename() + "\"")
        .contentType(MediaType.APPLICATION_OCTET_STREAM)
        .contentLength(artifact.getSizeBytes())
        .body(resource);
  }

  private PluginVersion resolve(String name, String version) {
    PluginVersion found = versions.findByPluginNameAndVersion(name, version)
        .orElseThrow(() -> ApiException.notFound("插件版本 " + name + ":" + version));
    if (found.getStatus() != VersionStatus.PUBLISHED) {
      throw ApiException.forbidden("版本 " + name + ":" + version + " 未发布");
    }
    return found;
  }

  @GetMapping("/api/public/plugins/{name}/{version}/download")
  @Transactional
  public ResponseEntity<Resource> downloadByCoordinate(@PathVariable String name, @PathVariable String version) {
    return serve(resolve(name, version));
  }

  private ResponseEntity<Resource> serve(PluginVersion version) {
    Artifact artifact = version.getArtifact();
    if (artifact == null) {
      throw ApiException.badRequest("该版本没有可下载的制品");
    }
    Path path = storage.path(artifact.getStorageKey());
    if (!Files.exists(path)) {
      throw ApiException.notFound("制品文件");
    }
    count(artifact);
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + artifact.getFilename() + "\"")
        .header("X-Checksum-Sha256", artifact.getSha256())
        .contentType(MediaType.APPLICATION_OCTET_STREAM)
        .contentLength(Files.exists(path) ? artifact.getSizeBytes() : 0)
        .body(storage.load(artifact.getStorageKey()));
  }

  private void count(Artifact artifact) {
    try {
      String key = COUNTER_PREFIX + artifact.getId();
      if (redis.opsForValue().increment(key) == 1) {
        redis.expire(key, Duration.ofMinutes(10));
      }
    } catch (Exception ignored) {
      // Redis down: the download still works; the counter catches up later.
    }
  }

  public record ClientVersionView(
      String plugin,
      String version,
      String status,
      String channel,
      String checksumSha256,
      String filename,
      long sizeBytes,
      String apiVersion,
      String minimumAgentVersion,
      String downloadUrl) {
    static ClientVersionView of(PluginVersion v) {
      Artifact artifact = v.getArtifact();
      return new ClientVersionView(
          v.getPlugin().getName(),
          v.getVersion(),
          v.getStatus().name(),
          v.getChannel().name(),
          v.getChecksumSha256(),
          artifact == null ? null : artifact.getFilename(),
          artifact == null ? 0 : artifact.getSizeBytes(),
          v.getApiVersion(),
          v.getMinimumAgentVersion(),
          "/api/public/plugins/" + v.getPlugin().getName() + "/" + v.getVersion() + "/download");
    }
  }
}
