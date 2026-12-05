package io.github.weavergirl.registry.compat;

import io.github.weavergirl.registry.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Persisted verification so a version can always point at the report that let it in. */
@Getter
@Setter
@Entity
@Table(name = "verification_run")
public class VerificationRun extends BaseEntity {

  @Column(nullable = false, length = 8)
  private String verdict;

  @Column(nullable = false, length = 24)
  private String format;

  @Column(nullable = false, length = 512)
  private String summary;

  @Column(nullable = false, columnDefinition = "MEDIUMTEXT")
  private String checksJson;

  @Column(columnDefinition = "MEDIUMTEXT")
  private String extractedJson;

  @Column(length = 64)
  private String artifactSha256;

  @Column(nullable = false, length = 32)
  private String engineVersion;
}
