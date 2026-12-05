package io.github.weavergirl.registry.source;

import io.github.weavergirl.registry.common.BaseEntity;
import io.github.weavergirl.registry.plugin.Plugin;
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
 * A repository the plugin is developed in. One plugin can live in several repositories (a
 * monorepo plus an override fork, a snapshot repo, a vendor mirror), so the registry models the
 * source as a first-class object and every version points at the one it came from.
 */
@Getter
@Setter
@Entity
@Table(name = "plugin_source")
public class PluginSource extends BaseEntity {

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "plugin_id")
  private Plugin plugin;

  /** Canonical URL, e.g. https://github.com/weaver-girl/weaver-girl-plugin-template */
  @Column(nullable = false, unique = true, length = 512)
  private String url;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private SourceProvider provider = SourceProvider.OTHER;

  /** Branch, tag or commit the source is tracked at. */
  @Column(length = 128)
  private String defaultRef;

  /** Subdirectory inside the repository that holds this plugin, for monorepos. */
  @Column(length = 256)
  private String subdirectory;

  @Column(length = 512)
  private String note;

  private Instant lastSyncedAt;

  @Enumerated(EnumType.STRING)
  @Column(length = 16)
  private SyncStatus lastSyncStatus;

  @Column(columnDefinition = "TEXT")
  private String lastSyncMessage;

  @Column(nullable = false, length = 64)
  private String createdBy;
}
