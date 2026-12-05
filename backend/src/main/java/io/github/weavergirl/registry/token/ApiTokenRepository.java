package io.github.weavergirl.registry.token;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApiTokenRepository extends JpaRepository<ApiToken, Long> {

  Optional<ApiToken> findByPrefix(String prefix);

  java.util.List<ApiToken> findByOwnerIdOrderByIdDesc(Long ownerId);
}
