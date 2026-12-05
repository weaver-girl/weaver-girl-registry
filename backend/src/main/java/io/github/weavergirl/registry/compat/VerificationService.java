package io.github.weavergirl.registry.compat;

import io.github.weavergirl.registry.config.RegistryProperties;
import io.github.weavergirl.registry.plugin.PluginRepository;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** Wraps {@link PluginVerifier} with persistence and the platform's supported versions. */
@Service
public class VerificationService {

  private final PluginVerifier verifier;
  private final VerificationRunRepository runs;
  private final RegistryProperties properties;
  private final PluginRepository plugins;

  public VerificationService(
      PluginVerifier verifier,
      VerificationRunRepository runs,
      RegistryProperties properties,
      PluginRepository plugins) {
    this.verifier = verifier;
    this.runs = runs;
    this.properties = properties;
    this.plugins = plugins;
  }

  public VerificationReport verify(Path jar) {
    Set<String> known = plugins.findAll().stream().map(p -> p.getName()).collect(Collectors.toSet());
    return verifier.verify(
        jar.toFile(),
        properties.getSupportedApiVersion(),
        properties.getLatestAgentVersion(),
        known);
  }

  public VerificationRun persist(VerificationReport report, String sha256) {    VerificationRun run = new VerificationRun();
    run.setVerdict(report.verdict());
    run.setFormat(report.format());
    run.setSummary(report.summary());
    run.setChecksJson(verifier.checksJson(report.checks()));
    run.setExtractedJson(verifier.extractedJson(report.extracted()));
    run.setArtifactSha256(sha256);
    run.setEngineVersion(PluginVerifier.ENGINE_VERSION);
    return runs.save(run);
  }

  public Path materialize(byte[] bytes, String filename) throws IOException {
    Path dir = Files.createTempDirectory("registry-verify-");
    Path file = dir.resolve(filename.replaceAll("[^A-Za-z0-9._-]", "_"));
    Files.write(file, bytes);
    return file;
  }

  public VerificationRun find(Long id) {
    return runs.findById(id).orElseThrow(() -> io.github.weavergirl.registry.common.ApiException.notFound("校验报告"));
  }
}
