package io.github.weavergirl.registry.compat;

import java.util.List;
import java.util.Map;

/** JSON payload for verify endpoints (upload or from an existing version). */
public record VerifyResult(
    VerificationReport report,
    Long runId,
    String sha256,
    Long sizeBytes,
    String filename) {

  public VerifyView view() {
    return new VerifyView(
        runId, sha256, sizeBytes, filename, report.verdict(), report.format(), report.summary(),
        report.checks(), report.extracted(), report.errors().size());
  }

  public record VerifyView(
      Long runId,
      String sha256,
      Long sizeBytes,
      String filename,
      String verdict,
      String format,
      String summary,
      List<Check> checks,
      Map<String, Object> extracted,
      int errorCount) {}
}
