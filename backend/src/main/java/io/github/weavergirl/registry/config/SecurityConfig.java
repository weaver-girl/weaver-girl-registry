package io.github.weavergirl.registry.config;

import io.github.weavergirl.registry.auth.BearerAuthFilter;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

  private final RegistryProperties properties;

  public SecurityConfig(RegistryProperties properties) {
    this.properties = properties;
  }

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http, BearerAuthFilter bearerAuthFilter)
      throws Exception {
    http.csrf(csrf -> csrf.disable())
        .cors(cors -> cors.configurationSource(corsConfigurationSource()))
        .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(
            auth ->
                auth.requestMatchers("/api/auth/login", "/api/auth/bootstrap-status")
                    .permitAll()
                    .requestMatchers("/actuator/health", "/actuator/info")
                    .permitAll()
                    .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                    .permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/public/**")
                    .permitAll()
                    .requestMatchers("/api/artifacts/*/content", "/api/public/**")
                    .permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/**")
                    .authenticated()
                    // Every write needs both the role (MAINTAINER/ADMIN) and the write scope. A
                    // console JWT always carries both; a read-only CI token carries the role but
                    // not the scope, so it can read everything and change nothing.
                    .requestMatchers(HttpMethod.POST, "/api/**")
                    .access(writeAccess())
                    .requestMatchers(HttpMethod.PUT, "/api/**")
                    .access(writeAccess())
                    .requestMatchers(HttpMethod.PATCH, "/api/**")
                    .access(writeAccess())
                    .requestMatchers(HttpMethod.DELETE, "/api/**")
                    .access(writeAccess())
                    .requestMatchers("/api/auth/me", "/api/auth/password")
                    .authenticated()
                    .requestMatchers("/api/**")
                    .hasAnyRole("MAINTAINER", "ADMIN")
                    .anyRequest()
                    .permitAll())
        .exceptionHandling(
            ex ->
                ex.authenticationEntryPoint(
                        (request, response, authException) -> {
                          response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                          response.setContentType("application/json;charset=UTF-8");
                          response.getWriter()
                              .write("{\"status\":401,\"code\":\"UNAUTHORIZED\",\"message\":\"请先登录\"}");
                        })
                    .accessDeniedHandler(
                        (request, response, deniedException) -> {
                          response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                          response.setContentType("application/json;charset=UTF-8");
                          response.getWriter()
                              .write("{\"status\":403,\"code\":\"FORBIDDEN\",\"message\":\"没有权限执行该操作\"}");
                        }))
        .addFilterBefore(bearerAuthFilter, UsernamePasswordAuthenticationFilter.class);
    return http.build();
  }

  @Bean
  PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }

  /** Role AND write scope; a read-only CI token fails the second half. */
  private static org.springframework.security.authorization.AuthorizationManager<
          org.springframework.security.web.access.intercept.RequestAuthorizationContext>
      writeAccess() {
    return (authentication, context) -> {
      var auth = authentication.get();
      boolean role =
          auth.getAuthorities().stream()
              .anyMatch(
                  a ->
                      a.getAuthority().equals("ROLE_MAINTAINER")
                          || a.getAuthority().equals("ROLE_ADMIN"));
      boolean scope =
          auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("SCOPE_write"));
      return new org.springframework.security.authorization.AuthorizationDecision(role && scope);
    };
  }

  @Bean
  CorsConfigurationSource corsConfigurationSource() {
    CorsConfiguration config = new CorsConfiguration();
    config.setAllowedOrigins(
        List.of(properties.getCorsAllowedOrigins().split(",")).stream().map(String::trim).toList());
    config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Requested-With"));
    config.setExposedHeaders(List.of("Content-Disposition", "X-Total-Count"));
    config.setAllowCredentials(true);
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", config);
    return source;
  }
}
