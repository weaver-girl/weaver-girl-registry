package io.github.weavergirl.registry.pluginset;

import io.github.weavergirl.registry.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "plugin_set_item")
public class PluginSetItem extends BaseEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "set_id")
  private PluginSet set;

  @Column(nullable = false, length = 64)
  private String pluginName;

  @Column(nullable = false, length = 64)
  private String version;

  @Column(length = 512)
  private String reason;

  @Column(nullable = false)
  private int sortOrder;
}
