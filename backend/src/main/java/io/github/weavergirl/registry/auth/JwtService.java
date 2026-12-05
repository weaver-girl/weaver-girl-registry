package io.github.weavergirl.registry.auth;

import io.github.weavergirl.registry.common.ApiException;
import io.github.weavergirl.registry.config.RegistryProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import javax.crypto.SecretKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** Issues and verifies console JWTs. */
@Slf4j
@Component
public class JwtService {

  private final RegistryProperties properties;
  private SecretKey key;
  private Duration ttl;

  public JwtService(RegistryProperties properties) {
    this.properties = properties;
  }

  @PostConstruct
  void init() {
    String secret = properties.getJwt().getSecret();
    byte[] bytes;
    if (secret == null || secret.isBlank()) {
      bytes = new byte[32];
      new SecureRandom().nextBytes(bytes);
      log.warn(
          "registry.jwt.secret is empty: generated an ephemeral key, console sessions end on restart. "
              + "Set REGISTRY_JWT_SECRET in production.");
    } else {
      bytes = secret.getBytes(StandardCharsets.UTF_8);
      if (bytes.length < 32) {
        throw new IllegalStateException("registry.jwt.secret must be at least 32 bytes");
      }
    }
    this.key = Keys.hmacShaKeyFor(bytes);
    this.ttl = Duration.parse("PT" + properties.getJwt().getTtl().toUpperCase());
  }

  public String issue(String username, String role) {
    Instant now = Instant.now();
    return Jwts.builder()
        .subject(username)
        .claim("role", role)
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plus(ttl)))
        .signWith(key)
        .compact();
  }

  public Claims parse(String token) {
    try {
      return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    } catch (Exception e) {
      throw ApiException.forbidden("会话已失效，请重新登录");
    }
  }

  public String base64KeyHint() {
    return Base64.getEncoder().encodeToString(key.getEncoded()).substring(0, 6);
  }
}
