package io.github.weavergirl.registry.token;

import io.github.weavergirl.registry.auth.BearerAuthFilter;
import io.github.weavergirl.registry.common.ApiException;
import io.github.weavergirl.registry.user.AppUser;
import io.github.weavergirl.registry.user.AppUserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.security.Principal;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** CI tokens: created once, shown once, then stored only as a hash. */
@RestController
@RequestMapping("/api/tokens")
public class TokenController {

  private static final SecureRandom RANDOM = new SecureRandom();
  private static final String ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789";

  private final ApiTokenRepository tokens;
  private final AppUserRepository users;

  public TokenController(ApiTokenRepository tokens, AppUserRepository users) {
    this.tokens = tokens;
    this.users = users;
  }

  @GetMapping
  public List<TokenView> list(Principal principal) {
    AppUser owner = users.findByUsername(principal.getName()).orElseThrow();
    return tokens.findByOwnerIdOrderByIdDesc(owner.getId()).stream().map(TokenView::of).toList();
  }

  @PostMapping
  public CreatedToken create(Principal principal, @Valid @RequestBody CreateTokenRequest request) {
    AppUser owner = users.findByUsername(principal.getName()).orElseThrow();
    String prefix = random(6);
    String secret = random(38);
    ApiToken token = new ApiToken();
    token.setName(request.getName());
    token.setPrefix(prefix);
    token.setSecretHash(BearerAuthFilter.sha256(secret));
    token.setOwner(owner);
    token.setScopes(request.isWritable() ? "read,write" : "read");
    if (request.getExpiresInDays() != null && request.getExpiresInDays() > 0) {
      token.setExpiresAt(Instant.now().plusSeconds(request.getExpiresInDays() * 86400L));
    }
    tokens.save(token);
    String plaintext = BearerAuthFilter.TOKEN_MARKER + prefix + "_" + secret;
    return new CreatedToken(plaintext, TokenView.of(token));
  }

  @DeleteMapping("/{id}")
  public void revoke(Principal principal, @PathVariable Long id) {
    ApiToken token = tokens.findById(id).orElseThrow(() -> ApiException.notFound("令牌"));
    boolean owner = token.getOwner().getUsername().equals(principal.getName());
    boolean admin = users.findByUsername(principal.getName()).map(u -> u.getRole().isAdmin()).orElse(false);
    if (!owner && !admin) {
      throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "只能撤销自己的令牌");
    }
    token.setRevokedAt(Instant.now());
    tokens.save(token);
  }

  private static String random(int length) {
    StringBuilder sb = new StringBuilder(length);
    for (int i = 0; i < length; i++) {
      sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
    }
    return sb.toString();
  }

  public record TokenView(
      Long id,
      String name,
      String prefix,
      String scopes,
      Instant lastUsedAt,
      Instant expiresAt,
      Instant revokedAt,
      Instant createdAt) {
    static TokenView of(ApiToken token) {
      return new TokenView(
          token.getId(),
          token.getName(),
          token.getPrefix(),
          token.getScopes(),
          token.getLastUsedAt(),
          token.getExpiresAt(),
          token.getRevokedAt(),
          token.getCreatedAt());
    }
  }

  public record CreatedToken(String token, TokenView meta) {}

  public static class CreateTokenRequest {
    @NotBlank private String name;
    private boolean writable = true;
    private Long expiresInDays;

    public String getName() {
      return name;
    }

    public void setName(String name) {
      this.name = name;
    }

    public boolean isWritable() {
      return writable;
    }

    public void setWritable(boolean writable) {
      this.writable = writable;
    }

    public Long getExpiresInDays() {
      return expiresInDays;
    }

    public void setExpiresInDays(Long expiresInDays) {
      this.expiresInDays = expiresInDays;
    }
  }
}
