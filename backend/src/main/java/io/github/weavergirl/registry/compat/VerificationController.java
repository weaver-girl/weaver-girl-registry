package io.github.weavergirl.registry.compat;

import io.github.weavergirl.registry.artifact.ArtifactStorage;
import io.github.weavergirl.registry.common.ApiException;
import io.github.weavergirl.registry.plugin.PluginVersion;
import io.github.weavergirl.registry.plugin.PluginVersionRepository;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Dry-run verification: nothing is stored as a plugin version, only the report. */
@RestController
@RequestMapping("/api/verifications")
public class VerificationController {

  private final VerificationService verificationService;
  private final PluginVerifier verifier;
  private final PluginVersionRepository versions;
  private final io.github.weavergirl.registry.artifact.ArtifactStorage artifactStorage;

  public VerificationController(
      VerificationService verificationService,
      PluginVerifier verifier,
      PluginVersionRepository versions,
      io.github.weavergirl.registry.artifact.ArtifactStorage artifactStorage) {
    this.verificationService = verificationService;
    this.verifier = verifier;
    this.versions = versions;
    this.artifactStorage = artifactStorage;
  }

  @PostMapping
  public VerifyResult.VerifyView check(@RequestPart("file") MultipartFile file) throws IOException {
    if (file.isEmpty()) {
      throw ApiException.badRequest("文件为空");
    }
    String filename = file.getOriginalFilename() == null ? "plugin.jar" : file.getOriginalFilename();
    Path temp = Files.createTempFile("registry-verify-", ".jar");
    try {
      file.transferTo(temp);
      VerificationReport report = verificationService.verify(temp);
      String sha256 = sha256(temp);
      VerificationRun run = verificationService.persist(report, sha256);
      return new VerifyResult(report, run.getId(), sha256, temp.toFile().length(), filename).view();
    } finally {
      Files.deleteIfExists(temp);
    }
  }

  /** Re-runs the verifier against a version already in the registry. */
  @PostMapping("/versions/{id}")
  public VerifyResult.VerifyView verifyStored(@PathVariable Long id) {
    PluginVersion version = versions.findById(id).orElseThrow(() -> ApiException.notFound("版本"));
    if (version.getArtifact() == null) {
      throw ApiException.badRequest("该版本没有上传制品，无法校验");
    }
    Path path = artifactStorage.path(version.getArtifact().getStorageKey());
    if (!Files.exists(path)) {
      throw new ApiException(HttpStatus.CONFLICT, "ARTIFACT_MISSING", "制品文件已不在磁盘上");
    }
    VerificationReport report = verificationService.verify(path);
    VerificationRun run = verificationService.persist(report, version.getChecksumSha256());
    return new VerifyResult(report, run.getId(), version.getChecksumSha256(), version.getArtifact().getSizeBytes(),
        version.getArtifact().getFilename()).view();
  }

  @GetMapping("/{id}")
  public VerifyResult.VerifyView get(@PathVariable Long id) {
    VerificationRun run = verificationService.find(id);
    try {
      java.util.List<Check> checks = new com.fasterxml.jackson.databind.ObjectMapper()
          .readerForListOf(Check.class)
          .readValue(run.getChecksJson());
      var extracted = new com.fasterxml.jackson.databind.ObjectMapper()
          .readValue(run.getExtractedJson() == null ? "{}" : run.getExtractedJson(), java.util.Map.class);
      var report = new VerificationReport(run.getVerdict(), run.getFormat(), run.getSummary(), checks, extracted);
      return new VerifyResult(report, run.getId(), run.getArtifactSha256(), null, null).view();
    } catch (Exception e) {
      throw ApiException.badRequest("无法解析校验报告: " + e.getMessage());
    }
  }

  private static String sha256(Path path) throws IOException {
    return java.util.HexFormat.of().formatHex(ArtifactStorage.sha256().digest(Files.readAllBytes(path)));
  }
}
