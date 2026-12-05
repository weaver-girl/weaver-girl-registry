package io.github.weavergirl.registry.auth;

import io.github.weavergirl.registry.token.ApiToken;
import io.github.weavergirl.registry.token.ApiTokenRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads a token and its owner in one transaction. The filter runs outside any transaction, so
 * it cannot touch a lazy {@code owner} proxy itself.
 */
@Service
public class TokenAuthService {

  private final ApiTokenRepository tokens;

  public TokenAuthService(ApiTokenRepository tokens) {
    this.tokens = tokens;
  }

  public record TokenPrincipal(
      Long tokenId, String username, String role, List<String> scopes, boolean expired, boolean revoked,
      boolean ownerEnabled) {}

  @Transactional(readOnly = true)
  public Optional<TokenPrincipal> lookup(String prefix, String secretHash) {
    Optional<ApiToken> found = tokens.findByPrefix(prefix);
    if (found.isEmpty()) {
      return Optional.empty();
    }
    ApiToken token = found.get();
    boolean matches = java.security.MessageDigest.isEqual(
        secretHash.getBytes(java.nio.charset.StandardCharsets.UTF_8),
        token.getSecretHash().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    if (!matches) {
      return Optional.empty();
    }
    var owner = token.getOwner();
    return Optional.of(
        new TokenPrincipal(
            token.getId(),
            owner.getUsername(),
            owner.getRole().name(),
            List.of(token.getScopes().split(",")),
            token.getExpiresAt() != null && token.getExpiresAt().isBefore(Instant.now()),
            token.getRevokedAt() != null,
            owner.isEnabled()));
  }

  @Transactional
  public void touch(Long tokenId) {
    tokens.findById(tokenId).ifPresent(token -> {
      token.setLastUsedAt(Instant.now());
      tokens.save(token);
    });
  }
}
