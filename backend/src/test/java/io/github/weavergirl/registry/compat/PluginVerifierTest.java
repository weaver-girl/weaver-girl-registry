package io.github.weavergirl.registry.compat;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Unit tests for the publish gate: the verifier must mirror the loader's rules. */
class PluginVerifierTest {

  private final PluginVerifier verifier = new PluginVerifier(new com.fasterxml.jackson.databind.ObjectMapper());

  @TempDir Path temp;

  @Test
  void acceptsAWellFormedThirdPartyJar() throws IOException {
    Path jar = jar(
        Map.of(
            "META-INF/weaver-girl-plugin.properties",
            "plugin.name=demo\nplugin.version=1.2.0\nplugin.apiVersion=1.0.0\nplugin.minimumAgentVersion=1.0.0\n",
            "META-INF/weavergirl-capabilities", "demo\n",
            "META-INF/services/com.github.cc11001100.weavergirl.api.plugin.WeaverPlugin",
            "com.example.DemoPlugin\n",
            "com/example/DemoPlugin.class", classBytes(52)));

    VerificationReport report = verifier.verify(jar.toFile(), "1.0.0", "1.0.0", Set.of());

    assertThat(report.verdict()).isIn(VerificationReport.PASS, VerificationReport.WARN);
    assertThat(report.extracted()).containsEntry("pluginName", "demo").containsEntry("version", "1.2.0");
    assertThat(report.extracted()).containsEntry("javaTarget", "8");
    assertThat(report.errors()).isEmpty();
  }

  @Test
  void rejectsContractNewerThanThePlatform() throws IOException {
    Path jar = jar(
        Map.of(
            "META-INF/weaver-girl-plugin.properties",
            "plugin.name=demo\nplugin.version=1.0.0\nplugin.apiVersion=2.0.0\n",
            "META-INF/weavergirl-capabilities", "demo\n"));

    VerificationReport report = verifier.verify(jar.toFile(), "1.0.0", "1.0.0", Set.of());

    assertThat(report.verdict()).isEqualTo(VerificationReport.FAIL);
    assertThat(report.checks()).anyMatch(c -> c.code().equals("API_VERSION_TOO_NEW"));
  }

  @Test
  void rejectsAnAgentRequirementNewerThanLatest() throws IOException {
    Path jar = jar(
        Map.of(
            "META-INF/weaver-girl-plugin.properties",
            "plugin.name=demo\nplugin.version=1.0.0\nplugin.minimumAgentVersion=9.0.0\n",
            "META-INF/weavergirl-capabilities", "demo\n"));

    VerificationReport report = verifier.verify(jar.toFile(), "1.0.0", "1.0.0", Set.of());

    assertThat(report.verdict()).isEqualTo(VerificationReport.FAIL);
    assertThat(report.checks()).anyMatch(c -> c.code().equals("AGENT_TOO_OLD"));
  }

  @Test
  void rejectsAJarThatBundlesThePlatformApi() throws IOException {
    Path jar = jar(
        Map.of(
            "META-INF/weaver-girl-plugin.properties",
            "plugin.name=demo\nplugin.version=1.0.0\n",
            "com/github/cc11001100/weavergirl/api/plugin/WeaverPlugin.class", classBytes(52)));

    VerificationReport report = verifier.verify(jar.toFile(), "1.0.0", "1.0.0", Set.of());

    assertThat(report.verdict()).isEqualTo(VerificationReport.FAIL);
    assertThat(report.checks())
        .anyMatch(c -> c.code().equals("EMBEDDED_PLATFORM_CLASSES"));
  }

  @Test
  void rejectsANonZip() throws IOException {
    Path file = temp.resolve("notes.txt");
    Files.writeString(file, "not a jar");

    VerificationReport report = verifier.verify(file.toFile(), "1.0.0", "1.0.0", Set.of());

    assertThat(report.verdict()).isEqualTo(VerificationReport.FAIL);
    assertThat(report.checks()).anyMatch(c -> c.code().equals("NOT_A_ZIP"));
  }

  @Test
  void rejectsAnInvalidVersion() throws IOException {
    Path jar = jar(
        Map.of(
            "META-INF/weaver-girl-plugin.properties",
            "plugin.name=demo\nplugin.version=latest\n",
            "META-INF/weavergirl-capabilities", "demo\n"));

    VerificationReport report = verifier.verify(jar.toFile(), "1.0.0", "1.0.0", Set.of());

    assertThat(report.verdict()).isEqualTo(VerificationReport.FAIL);
    assertThat(report.checks()).anyMatch(c -> c.code().equals("VERSION_INVALID"));
  }

  @Test
  void acceptsABuiltinJarWithoutMetadataButWarns() throws IOException {
    Path jar = jar(Map.of("META-INF/weavergirl-capabilities", "jdbc\n"));

    VerificationReport report = verifier.verify(jar.toFile(), "1.0.0", "1.0.0", Set.of());

    assertThat(report.format()).isEqualTo("builtin");
    assertThat(report.extracted()).containsEntry("format", "builtin");
    // No version and no apiVersion are warnings, not errors: the built-in jars ship that way.
    assertThat(report.verdict()).isEqualTo(VerificationReport.WARN);
  }

  // ---- helpers ---------------------------------------------------------------

  private Path jar(Map<String, String> entries) throws IOException {
    Path path = temp.resolve("plugin-" + System.nanoTime() + ".jar");
    try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(path))) {
      for (Map.Entry<String, String> entry : entries.entrySet()) {
        out.putNextEntry(new JarEntry(entry.getKey()));
        if (entry.getKey().endsWith(".class")) {
          out.write(entry.getValue().getBytes(StandardCharsets.ISO_8859_1));
        } else {
          out.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
        }
        out.closeEntry();
      }
    }
    return path;
  }

  /** A minimal class-file header with the given major version, enough for the target probe. */
  private static String classBytes(int major) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.write(0xCA);
    out.write(0xFE);
    out.write(0xBA);
    out.write(0xBE);
    out.write(0);
    out.write(0);
    out.write((major >> 8) & 0xff);
    out.write(major & 0xff);
    return new String(out.toByteArray(), StandardCharsets.ISO_8859_1);
  }
}
