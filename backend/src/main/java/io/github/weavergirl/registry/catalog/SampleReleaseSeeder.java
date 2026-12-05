package io.github.weavergirl.registry.catalog;

import io.github.weavergirl.registry.config.RegistryProperties;
import io.github.weavergirl.registry.plugin.PluginRepository;
import io.github.weavergirl.registry.plugin.PluginVersionRepository;
import io.github.weavergirl.registry.plugin.VersionService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Demo data for a first run: publishes real built-in capability jars from the local Maven
 * repository so every screen has content. Development only — skipped when the jars are absent,
 * restart-safe (a duplicate is skipped, never overwritten), and limited to plugins the catalogue
 * already knows about so the demo data stays coherent.
 */
@Slf4j
@Component
@Order(2)
public class SampleReleaseSeeder implements ApplicationRunner {

  /** Capabilities worth demoing: one per category plus the ones the docs talk about most. */
  private static final List<String> DEMO_CAPABILITIES =
      List.of(
          "jdbc", "servlet", "tomcat", "springmvc", "mybatis", "hibernate", "redis", "kafka",
          "dubbo", "grpc", "okhttp", "logging", "trace", "exception", "reactor", "hikari");

  private final RegistryProperties properties;
  private final PluginRepository plugins;
  private final PluginVersionRepository versions;
  private final VersionService versionService;

  public SampleReleaseSeeder(
      RegistryProperties properties,
      PluginRepository plugins,
      PluginVersionRepository versions,
      VersionService versionService) {
    this.properties = properties;
    this.plugins = plugins;
    this.versions = versions;
    this.versionService = versionService;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (!properties.getBootstrap().isSeedSamplePlugins()) {
      return;
    }
    Path m2 = Path.of(System.getProperty("user.home"), ".m2", "repository", "io", "github", "cc11001100");
    int published = 0;
    for (String capability : DEMO_CAPABILITIES) {
      Path jar = findLocalJar(m2, capability);
      if (jar == null) {
        continue;
      }
      try {
        published += publish(capability, jar) ? 1 : 0;
      } catch (Exception e) {
        log.debug("Sample seed skipped {}: {}", capability, e.getMessage());
      }
    }
    if (published > 0) {
      log.info("Seeded {} sample plugin releases from the local Maven repository", published);
    }
  }

  /** Looks for {@code weaver-girl-{plugin,runtime}-<capability>/<version>/…-<version>.jar}. */
  private static Path findLocalJar(Path m2, String capability) {
    for (String prefix : List.of("weaver-girl-plugin-", "weaver-girl-runtime-")) {
      Path packageDir = m2.resolve(prefix + capability);
      if (!Files.isDirectory(packageDir)) {
        continue;
      }
      List<Path> candidates = new ArrayList<>();
      try (var versionDirs = Files.list(packageDir)) {
        versionDirs.filter(Files::isDirectory).forEach(versionDir -> {
          try (var files = Files.list(versionDir)) {
            files.filter(f -> f.getFileName().toString().endsWith(".jar")
                    && !f.getFileName().toString().contains("-sources")
                    && !f.getFileName().toString().contains("-javadoc"))
                .forEach(candidates::add);
          } catch (Exception ignored) {
            // Skip an unreadable version directory.
          }
        });
      } catch (Exception e) {
        continue;
      }
      if (!candidates.isEmpty()) {
        return candidates.stream().sorted().findFirst().orElse(null);
      }
    }
    return null;
  }

  /** Runs the publish pipeline as "system" so seeded rows are attributable like any other. */
  private boolean publish(String capability, Path jar) throws Exception {
    var previous = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
    try {
      org.springframework.security.core.context.SecurityContextHolder.getContext()
          .setAuthentication(
              new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                  "system", null, java.util.List.of()));
      return publishAsSystem(capability, jar);
    } finally {
      org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(previous);
    }
  }

  private boolean publishAsSystem(String capability, Path jar) throws Exception {
    var plugin = plugins.findByName(capability);
    if (plugin.isEmpty()) {
      return false;
    }
    String filename = jar.getFileName().toString();
    String version = jar.getParent().getFileName().toString();
    if (versions.findByPluginIdAndVersion(plugin.get().getId(), version).isPresent()) {
      return false;
    }
    versionService.publish(
        new VersionService.PublishRequest(
            Files.readAllBytes(jar),
            filename,
            capability,
            version,
            io.github.weavergirl.registry.plugin.ReleaseChannel.STABLE,
            null,
            "v1.0.0",
            "内置能力 jar（从本地 Maven 仓库导入的演示数据）",
            true,
            true,
            null,
            null,
            plugin.get().getOwnerTeam(),
            plugin.get().getHomepage(),
            plugin.get().getTags()),
        true);
    return true;
  }
}
