package io.github.weavergirl.registry.pluginset;

import io.github.weavergirl.registry.common.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * A named, pinned selection of plugin versions an agent deployment loads — the registry-side
 * answer to "which jars go into this environment's plugins/ directory". It is deliberately a
 * versioned export, not a live channel: a set that resolves differently tomorrow is not a
 * deployment manifest.
 */
@Getter
@Setter
@Entity
@Table(name = "plugin_set")
public class PluginSet extends BaseEntity {

  @Column(nullable = false, unique = true, length = 64)
  private String slug;

  @Column(nullable = false, length = 160)
  private String name;

  @Column(columnDefinition = "TEXT")
  private String description;

  @Column(nullable = false, length = 64)
  private String owner;

  @OneToMany(mappedBy = "set", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("sortOrder asc, id asc")
  private List<PluginSetItem> items = new ArrayList<>();
}
