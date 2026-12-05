package io.github.weavergirl.registry.plugin;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface PluginRepository extends JpaRepository<Plugin, Long>, JpaSpecificationExecutor<Plugin> {

  Optional<Plugin> findByName(String name);

  boolean existsByName(String name);

  long countByCategory(PluginCategory category);

  long countByStatus(PluginStatus status);
}
