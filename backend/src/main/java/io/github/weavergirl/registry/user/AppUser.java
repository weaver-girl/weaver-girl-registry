package io.github.weavergirl.registry.user;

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
@Table(name = "app_user")
public class AppUser extends BaseEntity {

  @Column(nullable = false, unique = true, length = 64)
  private String username;

  @Column(nullable = false, length = 128)
  private String displayName;

  @Column(nullable = false, length = 100)
  private String passwordHash;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private Role role = Role.VIEWER;

  @Column(nullable = false)
  private boolean enabled = true;
}
