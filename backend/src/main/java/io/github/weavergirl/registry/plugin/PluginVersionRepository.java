package io.github.weavergirl.registry.plugin;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PluginVersionRepository extends JpaRepository<PluginVersion, Long> {

  List<PluginVersion> findByPluginIdOrderByCreatedAtDesc(Long pluginId);

  List<PluginVersion> findByPluginIdAndStatusOrderByCreatedAtDesc(Long pluginId, VersionStatus status);

  Optional<PluginVersion> findByPluginIdAndVersion(Long pluginId, String version);

  Optional<PluginVersion> findByPluginNameAndVersion(String pluginName, String version);

  List<PluginVersion> findByPluginName(String pluginName);

  long countByPluginId(Long pluginId);

  long countByStatus(VersionStatus status);

  long countByVerificationStatus(VerificationStatus status);

  @Query("select v from PluginVersion v where v.status = :status order by v.publishedAt desc")
  Page<PluginVersion> findByStatus(@Param("status") VersionStatus status, Pageable pageable);

  @Query(
      "select v from PluginVersion v where (:pluginId is null or v.plugin.id = :pluginId) "
          + "and (:status is null or v.status = :status) order by v.createdAt desc")
  Page<PluginVersion> search(
      @Param("pluginId") Long pluginId, @Param("status") VersionStatus status, Pageable pageable);

  @Query("select v.plugin.name, v.version from PluginVersion v where v.status = 'PUBLISHED'")
  List<Object[]> findPublishedCoordinates();

  @Query(
      "select count(v) from PluginVersion v where v.plugin.id = :pluginId and v.status = 'PUBLISHED'")
  long countPublishedByPlugin(@Param("pluginId") Long pluginId);
}
