package io.github.weavergirl.registry.token;

import io.github.weavergirl.registry.common.BaseEntity;
import io.github.weavergirl.registry.user.AppUser;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/**
 * A CI token. Only the SHA-256 of the secret is stored; the plaintext is shown once at creation.
 * {@code prefix} is a short non-secret slice used to find the row before hashing.
 */
@Getter
@Setter
@Entity
@Table(name = "api_token")
public class ApiToken extends BaseEntity {

  @Column(nullable = false, length = 80)
  private String name;

  @Column(nullable = false, unique = true, length = 16)
  private String prefix;

  @Column(nullable = false, length = 64)
  private String secretHash;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "owner_id")
  private AppUser owner;

  @Column(nullable = false, length = 255)
  private String scopes;

  private Instant lastUsedAt;
  private Instant expiresAt;
  private Instant revokedAt;
}
