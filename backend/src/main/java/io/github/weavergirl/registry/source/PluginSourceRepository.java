package io.github.weavergirl.registry.source;

import io.github.weavergirl.registry.plugin.Plugin;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PluginSourceRepository extends JpaRepository<PluginSource, Long> {

  List<PluginSource> findByPluginIdOrderByIdAsc(Long pluginId);

  Optional<PluginSource> findByUrl(String url);

  long countByPluginId(Long pluginId);
}
