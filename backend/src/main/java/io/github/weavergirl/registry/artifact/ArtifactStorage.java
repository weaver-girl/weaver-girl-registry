package io.github.weavergirl.registry.artifact;

import io.github.weavergirl.registry.common.ApiException;
import io.github.weavergirl.registry.config.RegistryProperties;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.HexFormat;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

/**
 * Content-addressed local storage: {@code <root>/ab/cd/<sha256>/<filename>}. The SHA-256 is the
 * identity, so re-uploading the same jar produces one blob and every version shares it.
 */
@Slf4j
@Service
public class ArtifactStorage {

  private final RegistryProperties properties;
  private Path root;

  public ArtifactStorage(RegistryProperties properties) {
    this.properties = properties;
  }

  @PostConstruct
  void init() throws IOException {
    root = Path.of(properties.getStorageRoot()).toAbsolutePath().normalize();
    Files.createDirectories(root);
    log.info("Artifact storage root: {}", root);
  }

  public Path root() {
    return root;
  }

  /** Streams the upload to disk while hashing, so a 200 MB jar is never held in memory. */
  public Stored store(InputStream in, String filename) throws IOException {
    Path temp = Files.createTempFile(root, "upload-", ".tmp");
    MessageDigest digest = sha256();
    long size;
    try (DigestInputStream digesting = new DigestInputStream(in, digest)) {
      size = Files.copy(digesting, temp, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }
    String hash = HexFormat.of().formatHex(digest.digest());
    Path dir = root.resolve(hash.substring(0, 2)).resolve(hash.substring(2, 4)).resolve(hash);
    Path target = dir.resolve(sanitize(filename));
    if (Files.exists(target)) {
      Files.delete(temp);
    } else {
      Files.createDirectories(dir);
      Files.move(temp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }
    return new Stored(hash, size, root.relativize(target).toString(), target);
  }

  public void storeBytes(byte[] bytes, String filename) throws IOException {
    Stored stored;
    try (var in = new java.io.ByteArrayInputStream(bytes)) {
      stored = store(in, filename);
    }
    // Nothing else to do: the hash is the key and the blob now exists on disk.
    log.debug("Stored {} bytes as {}", bytes.length, stored.sha256());
  }

  public Resource load(String storageKey) {
    Path path = path(storageKey);
    if (!Files.exists(path)) {
      throw ApiException.notFound("制品文件");
    }
    return new FileSystemResource(path);
  }

  /** Resolves a stored key to an absolute path, refusing anything that escapes the root. */
  public Path path(String storageKey) {
    Path path = root.resolve(storageKey).normalize();
    if (!path.startsWith(root)) {
      throw ApiException.badRequest("非法制品路径");
    }
    return path;
  }

  /** Best-effort set-aside so a yanked blob is never served again. */
  public void quarantine(String storageKey) {
    try {
      Path path = root.resolve(storageKey);
      if (Files.exists(path)) {
        Files.move(path, path.resolveSibling(path.getFileName() + ".yanked"),
            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
      }
    } catch (IOException e) {
      log.warn("Could not quarantine {}: {}", storageKey, e.getMessage());
    }
  }

  static String sanitize(String filename) {
    String base = filename == null ? "artifact" : Path.of(filename).getFileName().toString();
    return base.replaceAll("[^A-Za-z0-9._-]", "_");
  }

  public static MessageDigest sha256() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  public record Stored(String sha256, long size, String storageKey, Path path) {}
}
