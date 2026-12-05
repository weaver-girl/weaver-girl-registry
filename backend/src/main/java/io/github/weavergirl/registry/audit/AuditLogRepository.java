package io.github.weavergirl.registry.audit;

import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

  @Query(
      "select a from AuditLog a where (:action is null or a.action = :action) "
          + "and (:targetType is null or a.targetType = :targetType) "
          + "order by a.id desc")
  Page<AuditLog> search(
      @Param("action") String action, @Param("targetType") String targetType, Pageable pageable);

  @Query("select count(a) from AuditLog a where a.createdAt >= :since")
  long countSince(@Param("since") Instant since);
}
