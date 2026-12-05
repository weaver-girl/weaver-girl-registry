package io.github.weavergirl.registry.compat;

import java.util.List;
import java.util.Map;

/** The result of inspecting one uploaded jar. */
public record VerificationReport(
    String verdict,
    String format,
    String summary,
    List<Check> checks,
    Map<String, Object> extracted) {

  public static final String PASS = "PASS";
  public static final String WARN = "WARN";
  public static final String FAIL = "FAIL";

  public static String verdictOf(List<Check> checks) {
    boolean error = checks.stream().anyMatch(c -> c.severity() == Check.Severity.ERROR);
    if (error) {
      return FAIL;
    }
    boolean warn = checks.stream().anyMatch(c -> c.severity() == Check.Severity.WARN);
    return warn ? WARN : PASS;
  }

  public List<Check> errors() {
    return checks.stream().filter(c -> c.severity() == Check.Severity.ERROR).toList();
  }
}
