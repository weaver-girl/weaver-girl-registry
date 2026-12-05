package io.github.weavergirl.registry.plugin;

import io.github.weavergirl.registry.artifact.Artifact;
import io.github.weavergirl.registry.common.BaseEntity;
import io.github.weavergirl.registry.compat.VerificationRun;
import io.github.weavergirl.registry.source.PluginSource;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/**
 * One immutable release of a plugin: the artifact, where it came from, what it declares and
 * whether the platform has verified it. Metadata fields are a denormalised copy of the jar's
 * {@code META-INF/weaver-girl-plugin.properties}, so listings never open the blob.
 */
@Getter
@Setter
@Entity
@Table(name = "plugin_version")
public class PluginVersion extends BaseEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "plugin_id")
  private Plugin plugin;

  @Column(nullable = false, length = 64)
  private String version;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private ReleaseChannel channel = ReleaseChannel.STABLE;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private VersionStatus status = VersionStatus.DRAFT;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "source_id")
  private PluginSource source;

  /** Git ref this build came from: tag, branch or full commit SHA. */
  @Column(length = 160)
  private String sourceRef;

  @Column(columnDefinition = "TEXT")
  private String releaseNotes;

  @Column(length = 64)
  private String checksumSha256;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "artifact_id")
  private Artifact artifact;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "verification_run_id")
  private VerificationRun verificationRun;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 8)
  private VerificationStatus verificationStatus = VerificationStatus.NONE;

  @Column(length = 32)
  private String apiVersion;

  @Column(length = 32)
  private String minimumAgentVersion;

  @Column(length = 512)
  private String depends;

  @Column(length = 512)
  private String requires;

  @Column(length = 1024)
  private String exports;

  @Column(length = 512)
  private String targetFrameworks;

  @Column(length = 1024)
  private String capabilities;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private MetadataSource metadataSource = MetadataSource.UNKNOWN;

  @Column(length = 32)
  private String buildTool;

  @Column(length = 16)
  private String javaTarget;

  private Instant publishedAt;
  private Instant yankedAt;
  private Instant verifiedAt;

  @Column(nullable = false, length = 64)
  private String createdBy;
}
