package io.github.weavergirl.registry.compat;

import java.util.List;

/** One line in a verification report. */
public record Check(
    String code,
    Severity severity,
    String title,
    String detail,
    String hint) {

  public enum Severity {
    ERROR,
    WARN,
    INFO,
    PASS
  }

  public static Check pass(String code, String title, String detail) {
    return new Check(code, Severity.PASS, title, detail, null);
  }

  public static Check warn(String code, String title, String detail, String hint) {
    return new Check(code, Severity.WARN, title, detail, hint);
  }

  public static Check error(String code, String title, String detail, String hint) {
    return new Check(code, Severity.ERROR, title, detail, hint);
  }

  public static Check info(String code, String title, String detail) {
    return new Check(code, Severity.INFO, title, detail, null);
  }

  public static List<Check> single(Check check) {
    return List.of(check);
  }
}
