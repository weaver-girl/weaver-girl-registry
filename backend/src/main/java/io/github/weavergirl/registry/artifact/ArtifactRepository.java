package io.github.weavergirl.registry.artifact;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArtifactRepository extends JpaRepository<Artifact, Long> {

  Optional<Artifact> findBySha256(String sha256);
}
