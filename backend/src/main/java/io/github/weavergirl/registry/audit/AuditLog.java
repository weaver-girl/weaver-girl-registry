package io.github.weavergirl.registry.audit;

import io.github.weavergirl.registry.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Append-only record of every state change. Written on the same request thread as the change, so a
 * refused change leaves no row and an accepted one always does.
 */
@Getter
@Setter
@Entity
@Table(name = "audit_log")
public class AuditLog extends BaseEntity {

  @Column(nullable = false, length = 80)
  private String actor;

  @Column(nullable = false, length = 16)
  private String actorType;

  @Column(nullable = false, length = 64)
  private String action;

  @Column(nullable = false, length = 32)
  private String targetType;

  @Column(length = 64)
  private String targetId;

  @Column(length = 256)
  private String targetLabel;

  @Column(columnDefinition = "TEXT")
  private String detail;

  @Column(length = 64)
  private String ip;
}
