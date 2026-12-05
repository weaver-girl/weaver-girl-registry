package io.github.weavergirl.registry.compat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Static verification of a plugin jar before it is admitted to the registry. Every check mirrors a
 * rule the agent's loader enforces at runtime, so a PASS here means the jar will not be rejected
 * for the reasons the loader knows about:
 *
 * <ol>
 *   <li>the jar is a valid zip and carries the plugin contract files
 *   <li>{@code plugin.name} is present and the jar declares at least one capability or service
 *   <li>{@code plugin.apiVersion} is not newer than the contract this registry supports
 *   <li>{@code plugin.minimumAgentVersion} is not newer than the latest agent release
 *   <li>the jar does not bundle {@code weaver-girl-api} / {@code weaver-girl-core} / slf4j /
 *       byte-buddy (bundling the API breaks parent-first delegation; see the template's contract)
 *   <li>capabilities and ServiceLoader entries are consistent, and every service class is present
 *   <li>{@code depends}/{@code requires} entries do not name the plugin itself
 *   <li>the version is valid semver
 * </ol>
 */
@Slf4j
@Service
public class PluginVerifier {

  public static final String ENGINE_VERSION = "registry-verifier/1.0";

  /** Classes the agent owns; a plugin jar must never carry them. */
  private static final List<String> FORBIDDEN_PREFIXES =
      List.of(
          "com/github/cc11001100/weavergirl/api/",
          "com/github/cc11001100/weavergirl/core/",
          "org/slf4j/",
          "net/bytebuddy/");

  private final ObjectMapper objectMapper;

  public PluginVerifier(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  public VerificationReport verify(
      File jar,
      String supportedApiVersion,
      String latestAgentVersion,
      Set<String> knownPluginNames) {
    List<Check> checks = new ArrayList<>();
    Map<String, Object> extracted = new LinkedHashMap<>();
    extracted.put("filename", jar.getName());
    extracted.put("sizeBytes", jar.length());

    if (!jar.isFile() || jar.length() == 0) {
      checks.add(Check.error("JAR_EMPTY", "文件为空", "上传的文件是 0 字节或不存在", null));
      return report("jar", checks, extracted);
    }

    try (JarFile jarFile = new JarFile(jar)) {
      PluginJarReader.JarFacts facts = PluginJarReader.read(jar.toPath());
      inspect(jarFile, facts, checks, extracted, supportedApiVersion, latestAgentVersion, knownPluginNames);
      String format = String.valueOf(extracted.getOrDefault("format", "jar"));
      return report(format, checks, extracted);
    } catch (java.util.zip.ZipException e) {
      checks.add(
          Check.error(
              "NOT_A_ZIP",
              "不是有效的 jar/zip",
              e.getMessage(),
              "上传的是 Maven 打包出来的插件 jar（mvn package 的 target/*.jar），不是源码压缩包"));
    } catch (IOException e) {
      checks.add(Check.error("READ_FAILED", "无法读取 jar", e.getMessage(), null));
    }
    return report("jar", checks, extracted);
  }

  private void inspect(
      JarFile jarFile,
      PluginJarReader.JarFacts facts,
      List<Check> checks,
      Map<String, Object> extracted,
      String supportedApiVersion,
      String latestAgentVersion,
      Set<String> knownPluginNames) {
    Properties props = facts.properties();

    // --- format ----------------------------------------------------------------
    boolean hasMetadata = props.containsKey("plugin.name");
    String format =
        hasMetadata ? "third-party" : (facts.capabilities().isEmpty() ? "unknown" : "builtin");
    extracted.put("format", format);
    extracted.put("hasMetadata", hasMetadata);

    if (!facts.isPluginJar()) {
      checks.add(
          Check.error(
              "NOT_A_PLUGIN_JAR",
              "缺少插件契约文件",
              "jar 里没有 META-INF/weaver-girl-plugin.properties、META-INF/services/…WeaverPlugin 或 "
                  + "META-INF/weavergirl-capabilities 中的任何一个",
              "第三方插件请按 weaver-girl-plugin-template 组织 META-INF；内置能力 jar 由底座构建产出"));
    } else {
      checks.add(
          Check.pass(
              "PLUGIN_CONTRACT",
              "插件契约文件齐全",
              (hasMetadata ? "含插件元数据；" : "内置能力 jar（无元数据文件）；")
                  + "capabilities="
                  + facts.capabilities().size()
                  + "，服务类="
                  + facts.serviceClasses().size()));
    }

    // --- name ------------------------------------------------------------------
    String name = facts.prop("plugin.name");
    if (hasMetadata && (name == null || name.isBlank())) {
      checks.add(Check.error("NAME_MISSING", "plugin.name 缺失", "元数据文件没有 plugin.name", "插件名是配置、依赖与启停的唯一键"));
    } else if (name != null) {
      if (!name.matches("[a-z0-9][a-z0-9._-]{1,63}")) {
        checks.add(
            Check.warn(
                "NAME_FORMAT",
                "插件名不规范",
                "plugin.name=" + name + "，建议小写字母/数字/点/连字符，2-64 字符",
                null));
      } else {
        checks.add(Check.pass("NAME_OK", "插件名合法", "plugin.name=" + name));
      }
      String artifactName = facts.artifactName().orElse(null);
      if (artifactName != null && !artifactName.equals(name)) {
        checks.add(
            Check.info(
                "NAME_ARTIFACT_DIFF",
                "插件名与 Maven artifactId 不同",
                "plugin.name=" + name + "，artifactId=" + artifactName + "（合法，加载器按 name 匹配）"));
      }
      if (knownPluginNames != null && knownPluginNames.stream().noneMatch(n -> n.equals(name))) {
        checks.add(
            Check.info(
                "NEW_PLUGIN",
                "注册了一个新插件名",
                "注册表里还没有 '" + name + "'，首次发布将自动创建插件档案"));
      }
    }
    extracted.put("pluginName", name);

    // --- version ---------------------------------------------------------------
    String version = facts.prop("plugin.version");
    if (version == null) {
      String fromPom = facts.pom().version();
      checks.add(
          Check.warn(
              "VERSION_MISSING",
              "plugin.version 缺失",
              fromPom == null ? "元数据与 pom 里都没有版本号" : "元数据缺失，回退到 Maven 版本 " + fromPom,
              "显式写 plugin.version，加载器与注册表都以它为准"));
      version = fromPom;
    } else if (!Version.isValid(version)) {
      checks.add(
          Check.error(
              "VERSION_INVALID",
              "版本号不是合法 semver",
              version,
              "加载器会拒绝非法版本格式的插件；用 1.2.3 / 1.2.3-beta.4 这种形式"));
    } else {
      checks.add(Check.pass("VERSION_OK", "版本号合法", version));
    }
    extracted.put("version", version);

    // --- apiVersion vs registry contract ---------------------------------------
    String apiVersion = facts.prop("plugin.apiVersion");
    extracted.put("apiVersion", apiVersion);
    if (apiVersion == null) {
      checks.add(
          Check.warn(
              "API_VERSION_MISSING",
              "未声明 plugin.apiVersion",
              "加载器会跳过契约校验直接加载（内置能力 jar 的兼容方式）",
              "第三方插件应写 plugin.apiVersion=1.0.0，让加载器在版本不匹配时提前拒绝"));
    } else if (!Version.isValid(apiVersion)) {
      checks.add(Check.error("API_VERSION_INVALID", "apiVersion 非法", apiVersion, null));
    } else if (Version.of(apiVersion).compareTo(Version.of(supportedApiVersion)) > 0) {
      checks.add(
          Check.error(
              "API_VERSION_TOO_NEW",
              "插件契约版本高于平台支持",
              "插件编译自 " + apiVersion + "，注册表/agent 支持到 " + supportedApiVersion,
              "升级底座后再发布，或把插件降到受支持的 weaver-girl-api"));
    } else {
      checks.add(
          Check.pass("API_VERSION_OK", "契约版本兼容", apiVersion + " ≤ " + supportedApiVersion));
    }

    // --- minimumAgentVersion ---------------------------------------------------
    String minAgent = facts.prop("plugin.minimumAgentVersion");
    extracted.put("minimumAgentVersion", minAgent);
    if (minAgent != null && Version.isValid(minAgent) && latestAgentVersion != null) {
      if (Version.of(latestAgentVersion).compareTo(Version.of(minAgent)) < 0) {
        checks.add(
            Check.error(
                "AGENT_TOO_OLD",
                "要求比当前 agent 更新的版本",
                "插件要求 agent ≥ " + minAgent + "，已发布的最新 agent 是 " + latestAgentVersion,
                "先发布对应版本的 agent，或降低 minimumAgentVersion"));
      } else {
        checks.add(
            Check.pass("AGENT_VERSION_OK", "agent 版本满足", "要求 ≥ " + minAgent + "，最新 " + latestAgentVersion));
      }
    } else if (minAgent != null && !Version.isValid(minAgent)) {
      checks.add(Check.error("AGENT_VERSION_INVALID", "minimumAgentVersion 非法", minAgent, null));
    }

    // --- capabilities / services ----------------------------------------------
    List<String> capabilities = facts.capabilities();
    List<String> services = facts.serviceClasses();
    extracted.put("capabilities", capabilities);
    extracted.put("serviceClasses", services);
    if (capabilities.isEmpty() && !services.isEmpty()) {
      checks.add(
          Check.warn(
              "CAPABILITIES_MISSING",
              "有服务类但没有 capability 清单",
              "META-INF/weavergirl-capabilities 缺失，加载器会按 jar 文件名推断能力名",
              "每个 name() 一行补进 capabilities，enabledPlugins/disabledPlugins 才能精确匹配"));
    }
    Set<String> present = allClassNames(jarFile);
    for (String service : services) {
      if (!present.contains(service.replace('.', '/') + ".class")) {
        checks.add(
            Check.error(
                "SERVICE_CLASS_MISSING",
                "ServiceLoader 声明的类不存在",
                service,
                "META-INF/services 里写了类名，但 jar 里没有对应的 .class"));
      }
    }
    if (!services.isEmpty() && services.stream().allMatch(s -> present.contains(s.replace('.', '/') + ".class"))) {
      checks.add(Check.pass("SERVICES_RESOLVED", "服务类全部存在", services.size() + " 个 WeaverPlugin 实现"));
    }

    // --- depends / requires ----------------------------------------------------
    List<String> depends = PluginJarReader.splitCsv(props.getProperty("plugin.depends"));
    List<String> requires = PluginJarReader.splitCsv(props.getProperty("plugin.requires"));
    extracted.put("depends", depends);
    extracted.put("requires", requires);
    if (name != null && (depends.contains(name) || requires.contains(name))) {
      checks.add(Check.error("SELF_DEPENDENCY", "依赖了自身", name, "删掉 depends/requires 里指向自己的那一项"));
    }
    List<String> exports = PluginJarReader.splitCsv(props.getProperty("plugin.exports"));
    extracted.put("exports", exports);
    if (!exports.isEmpty() && depends.isEmpty()) {
      checks.add(
          Check.info(
              "EXPORTS_UNUSED",
              "导出了包但没有声明 depends",
              String.join(", ", exports)));
    }
    List<String> frameworks = PluginJarReader.splitCsv(props.getProperty("plugin.targetFrameworks"));
    extracted.put("targetFrameworks", frameworks);

    // --- embedded platform classes -------------------------------------------
    List<String> offenders = new ArrayList<>();
    for (String className : present) {
      for (String prefix : FORBIDDEN_PREFIXES) {
        if (className.startsWith(prefix)) {
          offenders.add(className);
          break;
        }
      }
    }
    if (!offenders.isEmpty()) {
      int shown = Math.min(offenders.size(), 5);
      checks.add(
          Check.error(
              "EMBEDDED_PLATFORM_CLASSES",
              "jar 内打包了底座/共享依赖",
              "发现 " + offenders.size() + " 个不该随插件发布的类，例如 " + String.join(", ", offenders.subList(0, shown)),
              "weaver-girl-api 等必须是 provided 作用域；打包会破坏 parent-first 委派（见模板契约规则）"));
    } else {
      checks.add(Check.pass("NO_EMBEDDED_PLATFORM", "未打包底座与共享依赖", "api/core/slf4j/byte-buddy 的类均不在 jar 内"));
    }

    // --- build metadata --------------------------------------------------------
    String buildTool = facts.pom().buildTool();
    String javaTarget = facts.pom().javaTarget();
    extracted.put("maven", mavenInfo(facts));
    extracted.put("buildTool", buildTool);
    extracted.put("javaTarget", javaTarget);
    if (javaTarget != null) {
      checks.add(Check.info("JAVA_TARGET", "编译目标 JDK", "class 文件版本对应 Java " + javaTarget));
    }
    if (facts.pom().artifactId() == null) {
      checks.add(
          Check.info(
              "NO_MAVEN_METADATA",
              "无 Maven 元数据",
              "jar 里没有 META-INF/maven/…/pom.properties，artifactId/版本只能靠文件名推断"));
    }
  }

  private static Map<String, Object> mavenInfo(PluginJarReader.JarFacts facts) {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("groupId", facts.pom().groupId());
    map.put("artifactId", facts.pom().artifactId());
    map.put("version", facts.pom().version());
    return map;
  }

  private static Set<String> allClassNames(JarFile jarFile) {
    Set<String> names = new HashSet<>();
    Enumeration<JarEntry> entries = jarFile.entries();
    while (entries.hasMoreElements()) {
      JarEntry entry = entries.nextElement();
      if (entry.getName().endsWith(".class")) {
        names.add(entry.getName());
      }
    }
    return names;
  }

  private VerificationReport report(String format, List<Check> checks, Map<String, Object> extracted) {
    String verdict = VerificationReport.verdictOf(checks);
    long errors = checks.stream().filter(c -> c.severity() == Check.Severity.ERROR).count();
    long warns = checks.stream().filter(c -> c.severity() == Check.Severity.WARN).count();
    String summary =
        switch (verdict) {
          case VerificationReport.FAIL -> errors + " 项错误，插件不能入库";
          case VerificationReport.WARN -> "通过，但有 " + warns + " 项警告";
          default -> "全部检查通过";
        };
    return new VerificationReport(verdict, format, summary, checks, extracted);
  }

  public String checksJson(List<Check> checks) {
    try {
      return objectMapper.writeValueAsString(checks);
    } catch (Exception e) {
      return "[]";
    }
  }

  public String extractedJson(Map<String, Object> extracted) {
    try {
      return objectMapper.writeValueAsString(extracted);
    } catch (Exception e) {
      return "{}";
    }
  }

  /** Opens the uploaded file's stream for a follow-up adoption step without re-reading the disk. */
  public InputStream open(File jar) throws IOException {
    return java.nio.file.Files.newInputStream(jar.toPath());
  }
}
