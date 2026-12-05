package io.github.weavergirl.registry.pluginset;

/** Renders a manifest as YAML without pulling a YAML dependency into the API surface. */
public final class ManifestWriter {

  private ManifestWriter() {}

  public static String yaml(PluginSetController.Manifest manifest) {
    StringBuilder out = new StringBuilder();
    out.append("# Weaver-Girl plugin set\n");
    out.append("slug: ").append(quote(manifest.slug())).append('\n');
    out.append("name: ").append(quote(manifest.name())).append('\n');
    if (manifest.description() != null) {
      out.append("description: ").append(quote(manifest.description())).append('\n');
    }
    out.append("plugins:\n");
    for (PluginSetController.ManifestEntry entry : manifest.entries()) {
      out.append("  - name: ").append(quote(entry.plugin())).append('\n');
      out.append("    version: ").append(quote(entry.version())).append('\n');
      if (entry.filename() != null) {
        out.append("    file: ").append(quote(entry.filename())).append('\n');
      }
      out.append("    sha256: ").append(quote(entry.sha256())).append('\n');
      out.append("    url: ").append(quote(entry.downloadUrl())).append('\n');
      if (entry.apiVersion() != null) {
        out.append("    apiVersion: ").append(quote(entry.apiVersion())).append('\n');
      }
      if (entry.minimumAgentVersion() != null) {
        out.append("    minimumAgentVersion: ").append(quote(entry.minimumAgentVersion())).append('\n');
      }
      if (!entry.depends().isEmpty()) {
        out.append("    depends: [").append(entry.depends().stream().map(ManifestWriter::quote).reduce((a, b) -> a + ", " + b).orElse("")).append("]\n");
      }
      if (!entry.requires().isEmpty()) {
        out.append("    requires: [").append(entry.requires().stream().map(ManifestWriter::quote).reduce((a, b) -> a + ", " + b).orElse("")).append("]\n");
      }
    }
    if (!manifest.unresolved().isEmpty()) {
      out.append("unresolved:\n");
      for (String missing : manifest.unresolved()) {
        out.append("  - ").append(quote(missing)).append('\n');
      }
    }
    return out.toString();
  }

  private static String quote(String value) {
    if (value == null) {
      return "\"\"";
    }
    return '"' + value.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
  }
}
