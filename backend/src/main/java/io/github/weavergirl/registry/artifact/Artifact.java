package io.github.weavergirl.registry.artifact;

import io.github.weavergirl.registry.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Content-addressed blob on disk. Deduplicated by SHA-256 across versions and plugins. */
@Getter
@Setter
@Entity
@Table(name = "artifact")
public class Artifact extends BaseEntity {

  @Column(nullable = false, unique = true, length = 64)
  private String sha256;

  @Column(nullable = false)
  private long sizeBytes;

  @Column(nullable = false, length = 256)
  private String filename;

  @Column(nullable = false, length = 128)
  private String contentType;

  @Column(nullable = false, length = 512)
  private String storageKey;

  @Column(nullable = false)
  private long downloads;

  @Column(nullable = false, length = 64)
  private String uploadedBy;
}
