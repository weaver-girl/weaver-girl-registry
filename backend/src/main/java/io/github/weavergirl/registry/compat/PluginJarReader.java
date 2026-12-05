package io.github.weavergirl.registry.compat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

/**
 * Reads the three files that make a jar a weaver-girl plugin, exactly as the agent's loader does:
 *
 * <ul>
 *   <li>{@code META-INF/weaver-girl-plugin.properties} — jar-level metadata (name, version,
 *       apiVersion, minimumAgentVersion, depends/requires/exports/targetFrameworks)
 *   <li>{@code META-INF/services/com.github.cc11001100.weavergirl.api.plugin.WeaverPlugin} —
 *       ServiceLoader registration, one plugin class per line
 *   <li>{@code META-INF/weavergirl-capabilities} — plugin {@code name()} per line, what
 *       {@code enabledPlugins}/{@code disabledPlugins} match before any class loads
 * </ul>
 *
 * Built-in capability jars ship without the properties file, so the reader derives what it can
 * from the capability marker, the file name and the embedded Maven pom.
 */
public final class PluginJarReader {

  public static final String METADATA_PATH = "META-INF/weaver-girl-plugin.properties";
  public static final String SERVICE_PATH =
      "META-INF/services/com.github.cc11001100.weavergirl.api.plugin.WeaverPlugin";
  public static final String CAPABILITIES_PATH = "META-INF/weavergirl-capabilities";

  private PluginJarReader() {}

  public static JarFacts read(Path jarPath) throws IOException {
    try (JarFile jar = new JarFile(jarPath.toFile())) {
      Properties props = readProperties(jar);
      List<String> capabilities = readLines(jar, CAPABILITIES_PATH);
      List<String> services = readLines(jar, SERVICE_PATH);
      Manifest manifest = jar.getManifest();
      PomInfo pom = readPom(jar);
      return new JarFacts(
          props,
          capabilities,
          services,
          manifest == null ? Map.of() : manifestAttributes(manifest),
          pom,
          jarPath.getFileName().toString());
    }
  }

  private static Properties readProperties(JarFile jar) throws IOException {
    Properties props = new Properties();
    JarEntry entry = jar.getJarEntry(METADATA_PATH);
    if (entry != null) {
      try (InputStream in = jar.getInputStream(entry)) {
        props.load(in);
      }
    }
    return props;
  }

  private static List<String> readLines(JarFile jar, String path) throws IOException {
    JarEntry entry = jar.getJarEntry(path);
    if (entry == null) {
      return List.of();
    }
    List<String> lines = new ArrayList<>();
    try (var reader =
        new java.io.BufferedReader(new java.io.InputStreamReader(jar.getInputStream(entry), java.nio.charset.StandardCharsets.UTF_8))) {
      String line;
      while ((line = reader.readLine()) != null) {
        String trimmed = line.trim();
        if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
          lines.add(trimmed);
        }
      }
    }
    return lines;
  }

  private static Map<String, String> manifestAttributes(Manifest manifest) {
    Attributes attrs = manifest.getMainAttributes();
    Map<String, String> out = new HashMap<>();
    out.put("Implementation-Title", attrs.getValue("Implementation-Title"));
    out.put("Implementation-Version", attrs.getValue("Implementation-Version"));
    out.put("Implementation-Vendor", attrs.getValue("Implementation-Vendor"));
    out.put("Build-Jdk", attrs.getValue("Build-Jdk"));
    out.put("Build-Jdk-Spec", attrs.getValue("Build-Jdk-Spec"));
    out.put("Created-By", attrs.getValue("Created-By"));
    out.put("Multi-Release", attrs.getValue("Multi-Release"));
    return out;
  }

  private static PomInfo readPom(JarFile jar) {
    PomInfo info = new PomInfo(null, null, null, null, null, null);
    java.util.Enumeration<JarEntry> entries = jar.entries();
    while (entries.hasMoreElements()) {
      JarEntry entry = entries.nextElement();
      String name = entry.getName();
      if (name.startsWith("META-INF/maven/") && name.endsWith("/pom.properties")) {
        Properties props = new Properties();
        try (InputStream in = jar.getInputStream(entry)) {
          props.load(in);
        } catch (IOException e) {
          continue;
        }
        info =
            new PomInfo(
                props.getProperty("groupId"),
                props.getProperty("artifactId"),
                props.getProperty("version"),
                info.buildTool(),
                info.javaTarget(),
                null);
      }
    }
    // The pom itself, when present, says which build tool and which compiler target was used.
    String pomXml = "";
    JarEntry pomEntry = jar.getJarEntry("META-INF/maven/" + (info.groupId() == null ? "" : info.groupId())
        + "/" + (info.artifactId() == null ? "" : info.artifactId()) + "/pom.xml");
    if (pomEntry != null) {
      try (InputStream in = jar.getInputStream(pomEntry)) {
        pomXml = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
      } catch (IOException ignored) {
        // Falls back to the class-file probe below.
      }
    }
    String buildTool = detectBuildTool(pomXml);
    String javaTarget = detectJavaTarget(jar);
    return new PomInfo(
        info.groupId(), info.artifactId(), info.version(), buildTool, javaTarget,
        null);
  }

  private static String detectBuildTool(String pomXml) {
    if (pomXml == null || pomXml.isBlank()) {
      return null;
    }
    if (pomXml.contains("maven-compiler-plugin") || pomXml.contains("<maven.compiler.")) {
      return "maven";
    }
    if (pomXml.contains("kotlin-maven-plugin")) {
      return "maven+kotlin";
    }
    return "maven";
  }

  /** Reads the major bytecode version of the first class entry: 52 = Java 8, 55 = 11, 61 = 17, 65 = 21. */
  static String detectJavaTarget(JarFile jar) {
    java.util.Enumeration<JarEntry> entries = jar.entries();
    while (entries.hasMoreElements()) {
      JarEntry entry = entries.nextElement();
      if (!entry.getName().endsWith(".class") || entry.getName().startsWith("META-INF/")) {
        continue;
      }
      try (InputStream in = jar.getInputStream(entry)) {
        byte[] header = in.readNBytes(8);
        if (header.length < 8) {
          continue;
        }
        int major = ((header[6] & 0xff) << 8) | (header[7] & 0xff);
        return javaVersionFor(major);
      } catch (IOException e) {
        return null;
      }
    }
    return null;
  }

  static String javaVersionFor(int major) {
    return switch (major) {
      case 45 -> "1.1";
      case 46 -> "1.2";
      case 47 -> "1.3";
      case 48 -> "1.4";
      case 49 -> "1.5";
      case 50 -> "6";
      case 51 -> "7";
      case 52 -> "8";
      case 53 -> "9";
      case 54 -> "10";
      case 55 -> "11";
      case 56 -> "12";
      case 57 -> "13";
      case 58 -> "14";
      case 59 -> "15";
      case 60 -> "16";
      case 61 -> "17";
      case 62 -> "18";
      case 63 -> "19";
      case 64 -> "20";
      case 65 -> "21";
      case 66 -> "22";
      case 67 -> "23";
      case 68 -> "24";
      case 69 -> "25";
      default -> "unknown(" + major + ")";
    };
  }

  public static List<String> splitCsv(String value) {
    Set<String> out = new LinkedHashSet<>();
    if (value == null) {
      return List.of();
    }
    for (String part : value.split(",")) {
      String trimmed = part.trim();
      if (!trimmed.isEmpty()) {
        out.add(trimmed);
      }
    }
    return List.copyOf(out);
  }

  public static String joinCsv(List<String> values) {
    return values == null || values.isEmpty() ? null : String.join(",", values);
  }

  public record PomInfo(String groupId, String artifactId, String version, String buildTool, String javaTarget, String packaging) {}

  public record JarFacts(
      Properties properties,
      List<String> capabilities,
      List<String> serviceClasses,
      Map<String, String> manifest,
      PomInfo pom,
      String filename) {

    public String prop(String key) {
      String value = properties.getProperty(key);
      return value == null || value.isBlank() ? null : value.trim();
    }

    public Optional<String> name() {
      return Optional.ofNullable(prop("plugin.name"));
    }

    public Optional<String> version() {
      return Optional.ofNullable(prop("plugin.version"));
    }

    public Optional<String> artifactName() {
      if (pom.artifactId() != null && !pom.artifactId().isBlank()) {
        return Optional.of(pom.artifactId());
      }
      String fromFile = filename.replaceAll("\\.jar$", "").replaceFirst("-\\d.*$", "");
      return fromFile.isBlank() ? Optional.empty() : Optional.of(fromFile);
    }

    /** Whether the jar carries the plugin contract at all. */
    public boolean isPluginJar() {
      return !capabilities.isEmpty() || !serviceClasses.isEmpty() || properties.containsKey("plugin.name");
    }
  }
}
