package io.github.weavergirl.registry.pluginset;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PluginSetRepository extends JpaRepository<PluginSet, Long> {

  Optional<PluginSet> findBySlug(String slug);

  boolean existsBySlug(String slug);
}
