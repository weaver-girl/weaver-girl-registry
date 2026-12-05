package io.github.weavergirl.registry.compat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Semver comparison faithful to the loader's own rules (see {@code
 * PluginCompatibilityChecker.compareVersions}): split on the first {@code -}, numeric components,
 * a missing part is 0, a pre-release is older than the release.
 */
public final class Version implements Comparable<Version> {

  private static final Pattern VALID = Pattern.compile("^\\d+(\\.\\d+){0,3}([-+].*)?$");

  private final String raw;
  private final int[] parts;
  private final String qualifier;

  private Version(String raw) {
    this.raw = raw;
    String core = raw;
    int dash = raw.indexOf('-');
    if (dash > 0) {
      core = raw.substring(0, dash);
    }
    int plus = core.indexOf('+');
    if (plus > 0) {
      core = core.substring(0, plus);
    }
    String[] pieces = core.split("\\.");
    this.parts = new int[4];
    for (int i = 0; i < Math.min(pieces.length, 4); i++) {
      this.parts[i] = parseOrZero(pieces[i]);
    }
    this.qualifier = dash > 0 ? raw.substring(dash + 1) : "";
  }

  public static Version of(String raw) {
    return new Version(raw == null ? "0.0.0" : raw.trim());
  }

  public static boolean isValid(String raw) {
    if (raw == null || raw.isBlank() || !VALID.matcher(raw).matches()) {
      return false;
    }
    for (String part : coreParts(raw)) {
      if (!part.chars().allMatch(Character::isDigit)) {
        return false;
      }
    }
    return true;
  }

  private static List<String> coreParts(String raw) {
    String core = raw;
    int cut = core.indexOf('-');
    if (cut < 0) {
      cut = core.indexOf('+');
    }
    if (cut > 0) {
      core = core.substring(0, cut);
    }
    List<String> out = new ArrayList<>();
    for (String p : core.split("\\.")) {
      out.add(p);
    }
    return out;
  }

  private static int parseOrZero(String value) {
    try {
      return Integer.parseInt(value);
    } catch (NumberFormatException e) {
      return 0;
    }
  }

  public boolean isPreRelease() {
    return !qualifier.isEmpty();
  }

  @Override
  public int compareTo(Version other) {
    for (int i = 0; i < 4; i++) {
      int cmp = Integer.compare(parts[i], other.parts[i]);
      if (cmp != 0) {
        return cmp;
      }
    }
    if (qualifier.isEmpty() && other.qualifier.isEmpty()) {
      return 0;
    }
    if (qualifier.isEmpty()) {
      return 1;
    }
    if (other.qualifier.isEmpty()) {
      return -1;
    }
    return qualifier.compareTo(other.qualifier);
  }

  public boolean isAtLeast(String other) {
    return compareTo(of(other)) >= 0;
  }

  @Override
  public String toString() {
    return raw;
  }

  /** Major.minor.patch, for grouping. */
  public String line() {
    return parts[0] + "." + parts[1] + "." + parts[2];
  }

  public Map<String, Integer> toMap() {
    Map<String, Integer> map = new LinkedHashMap<>();
    map.put("major", parts[0]);
    map.put("minor", parts[1]);
    map.put("patch", parts[2]);
    return map;
  }
}
