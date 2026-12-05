package io.github.weavergirl.registry.auth;

import io.github.weavergirl.registry.user.AppUser;
import io.github.weavergirl.registry.user.AppUserRepository;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Accepts either a console JWT ({@code Authorization: Bearer <jwt>}) or a CI token ({@code
 * Authorization: Bearer wgr_<prefix>_<secret>}). A token carries the role of its owner and the
 * scope {@code write} when it was issued with write permission.
 */
@Slf4j
@Component
public class BearerAuthFilter extends OncePerRequestFilter {

  public static final String TOKEN_MARKER = "wgr_";
  private static final String TOKEN_USED_CACHE = "registry:token:lastused:";

  private final JwtService jwtService;
  private final AppUserRepository userRepository;
  private final TokenAuthService tokenAuthService;
  private final StringRedisTemplate redis;

  public BearerAuthFilter(
      JwtService jwtService,
      AppUserRepository userRepository,
      TokenAuthService tokenAuthService,
      StringRedisTemplate redis) {
    this.jwtService = jwtService;
    this.userRepository = userRepository;
    this.tokenAuthService = tokenAuthService;
    this.redis = redis;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    if (SecurityContextHolder.getContext().getAuthentication() == null) {
      String header = request.getHeader(HttpHeaders.AUTHORIZATION);
      if (header != null && header.startsWith("Bearer ")) {
        String raw = header.substring(7).trim();
        if (raw.startsWith(TOKEN_MARKER)) {
          authenticateToken(raw);
        } else {
          authenticateJwt(raw);
        }
      }
    }
    chain.doFilter(request, response);
  }

  private void authenticateJwt(String raw) {
    var claims = parseJwt(raw);
    if (claims == null) {
      return;
    }
    Optional<AppUser> user = userRepository.findByUsername(claims.getSubject());
    if (user.isEmpty() || !user.get().isEnabled()) {
      return;
    }
    AppUser u = user.get();
    List<GrantedAuthority> authorities = authorities(u.getRole().name(), true);
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(new User(u.getUsername(), "", authorities), null, authorities));
  }

  private Claims parseJwt(String raw) {
    try {
      return jwtService.parse(raw);
    } catch (Exception ignored) {
      return null;
    }
  }

  private void authenticateToken(String raw) {
    String[] parts = raw.split("_", 3);
    if (parts.length != 3) {
      return;
    }
    Optional<TokenAuthService.TokenPrincipal> principal =
        tokenAuthService.lookup(parts[1], sha256(parts[2]));
    if (principal.isEmpty()) {
      return;
    }
    TokenAuthService.TokenPrincipal p = principal.get();
    if (p.revoked() || p.expired() || !p.ownerEnabled()) {
      return;
    }
    boolean writable = p.scopes().contains("write");
    List<GrantedAuthority> authorities = authorities(p.role(), writable);
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                new User(p.username(), "", authorities), p.scopes(), authorities));
    touchLastUsed(p.tokenId());
  }

  private void touchLastUsed(Long tokenId) {
    try {
      String key = TOKEN_USED_CACHE + tokenId;
      Boolean fresh = redis.opsForValue().setIfAbsent(key, "1", java.time.Duration.ofMinutes(1));
      if (Boolean.TRUE.equals(fresh)) {
        tokenAuthService.touch(tokenId);
      }
    } catch (Exception e) {
      log.debug("Redis unavailable while recording token use: {}", e.getMessage());
    }
  }

  static List<GrantedAuthority> authorities(String role, boolean writable) {
    List<GrantedAuthority> list = new ArrayList<>();
    list.add(new SimpleGrantedAuthority("ROLE_" + role));
    // A read-only CI token may not write even if its owner could.
    list.add(new SimpleGrantedAuthority(writable ? "SCOPE_write" : "SCOPE_read"));
    return list;
  }

  public static String sha256(String value) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
