package io.github.weavergirl.registry.plugin;

import io.github.weavergirl.registry.common.ApiException;
import io.github.weavergirl.registry.compat.VerificationReport;
import io.github.weavergirl.registry.compat.VerifyResult;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/versions")
public class VersionController {

  private final VersionService service;
  private final PluginVersionRepository versions;

  public VersionController(VersionService service, PluginVersionRepository versions) {
    this.service = service;
    this.versions = versions;
  }

  @GetMapping
  @org.springframework.transaction.annotation.Transactional(readOnly = true)
  public io.github.weavergirl.registry.common.PageResponse<PluginController.PluginVersionView> list(
      @RequestParam(required = false) Long pluginId,
      @RequestParam(required = false) VersionStatus status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    var pageable = org.springframework.data.domain.PageRequest.of(page, Math.min(size, 100));
    return io.github.weavergirl.registry.common.PageResponse.of(
        versions.search(pluginId, status, pageable), PluginController.PluginVersionView::of);
  }

  @GetMapping("/{id}")
  @org.springframework.transaction.annotation.Transactional(readOnly = true)
  public PluginController.PluginVersionView get(@PathVariable Long id) {
    return PluginController.PluginVersionView.of(
        versions.findById(id).orElseThrow(() -> ApiException.notFound("版本")));
  }

  /** Evidence: the stored verification report for this version. */
  @GetMapping("/{id}/verification")
  @org.springframework.transaction.annotation.Transactional(readOnly = true)
  public VerifyResult.VerifyView verification(@PathVariable Long id) {
    PluginVersion version = versions.findById(id).orElseThrow(() -> ApiException.notFound("版本"));
    if (version.getVerificationRun() == null) {
      throw ApiException.notFound("校验报告");
    }
    var run = version.getVerificationRun();
    try {
      var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
      java.util.List<io.github.weavergirl.registry.compat.Check> checks = mapper.readerForListOf(io.github.weavergirl.registry.compat.Check.class).readValue(run.getChecksJson());
      var extracted = mapper.readValue(run.getExtractedJson() == null ? "{}" : run.getExtractedJson(), java.util.Map.class);
      var report = new VerificationReport(run.getVerdict(), run.getFormat(), run.getSummary(), checks, extracted);
      return new VerifyResult(report, run.getId(), version.getChecksumSha256(),
          version.getArtifact() == null ? null : version.getArtifact().getSizeBytes(),
          version.getArtifact() == null ? null : version.getArtifact().getFilename()).view();
    } catch (Exception e) {
      throw ApiException.badRequest("无法解析校验报告: " + e.getMessage());
    }
  }

  @PostMapping(consumes = "multipart/form-data")
  public ResponseEntity<Object> publish(
      @RequestPart("file") MultipartFile file,
      @RequestParam(required = false) String pluginName,
      @RequestParam(required = false) String version,
      @RequestParam(required = false) ReleaseChannel channel,
      @RequestParam(required = false) Long sourceId,
      @RequestParam(required = false) String sourceRef,
      @RequestParam(required = false) String releaseNotes,
      @RequestParam(defaultValue = "true") boolean publish,
      @RequestParam(defaultValue = "false") boolean allowWarnings,
      @RequestParam(required = false) String displayName,
      @RequestParam(required = false) PluginCategory category,
      @RequestParam(required = false) String ownerTeam,
      @RequestParam(required = false) String homepage,
      @RequestParam(required = false) String tags)
      throws IOException {
    VersionService.PublishRequest request =
        new VersionService.PublishRequest(
            file.getBytes(), file.getOriginalFilename(), pluginName, version, channel, sourceId, sourceRef,
            releaseNotes, publish, allowWarnings, displayName, category, ownerTeam, homepage, tags);
    try {
      VersionService.PublishOutcome outcome = service.publish(request);
      Map<String, Object> body = new LinkedHashMap<>();
      body.put("version", PluginController.PluginVersionView.of(outcome.version()));
      body.put("plugin", outcome.plugin().getName());
      body.put("verification", new VerifyResult(outcome.report(), outcome.runId(),
          outcome.version().getChecksumSha256(), outcome.version().getArtifact().getSizeBytes(),
          outcome.version().getArtifact().getFilename()).view());
      return ResponseEntity.ok(body);
    } catch (VersionService.PublishRejected rejected) {
      Map<String, Object> body = new LinkedHashMap<>();
      body.put("status", HttpStatus.CONFLICT.value());
      body.put("code", "VERIFICATION_FAILED");
      body.put("message", rejected.getMessage());
      body.put("verification", new VerifyResult(rejected.report(), rejected.runId(), rejected.sha256(), null, null).view());
      return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }
  }

  @PutMapping("/{id}")
  public PluginController.PluginVersionView update(@PathVariable Long id, @RequestBody VersionService.UpdateVersionRequest request) {
    return PluginController.PluginVersionView.of(service.update(id, request));
  }

  @PostMapping("/{id}/publish")
  public PluginController.PluginVersionView publish(@PathVariable Long id) {
    return PluginController.PluginVersionView.of(service.changeStatus(id, VersionStatus.PUBLISHED));
  }

  @PostMapping("/{id}/yank")
  public PluginController.PluginVersionView yank(@PathVariable Long id) {
    return PluginController.PluginVersionView.of(service.changeStatus(id, VersionStatus.YANKED));
  }

  @PostMapping("/{id}/source")
  public PluginController.PluginVersionView attachSource(
      @PathVariable Long id, @RequestParam(required = false) Long sourceId, @RequestParam(required = false) String ref) {
    return PluginController.PluginVersionView.of(service.attachSource(id, sourceId, ref));
  }
}
