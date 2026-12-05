package io.github.weavergirl.registry.plugin;

import io.github.weavergirl.registry.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "plugin")
public class Plugin extends BaseEntity {

  /** Stable plugin identity; matches {@code plugin.name()} and configuration keys. */
  @Column(nullable = false, unique = true, length = 64)
  private String name;

  /** Maven artifact / jar base name, e.g. {@code weaver-girl-plugin-jdbc}. */
  @Column(nullable = false, length = 128)
  private String artifactName;

  @Column(nullable = false, length = 160)
  private String displayName;

  @Column(columnDefinition = "TEXT")
  private String description;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 32)
  private PluginCategory category = PluginCategory.OTHER;

  @Column(length = 128)
  private String ownerTeam;

  @Column(length = 512)
  private String homepage;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private PluginStatus status = PluginStatus.ACTIVE;

  @Column(length = 512)
  private String tags;

  @Column(nullable = false, length = 64)
  private String createdBy;
}
