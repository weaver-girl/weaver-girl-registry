package io.github.weavergirl.registry.auth;

import io.github.weavergirl.registry.common.ApiException;
import io.github.weavergirl.registry.user.AppUser;
import io.github.weavergirl.registry.user.AppUserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.security.Principal;
import lombok.Data;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private final AppUserRepository users;
  private final PasswordEncoder encoder;
  private final JwtService jwt;

  public AuthController(AppUserRepository users, PasswordEncoder encoder, JwtService jwt) {
    this.users = users;
    this.encoder = encoder;
    this.jwt = jwt;
  }

  @PostMapping("/login")
  public LoginResponse login(@Valid @RequestBody LoginRequest request) {
    AppUser user =
        users
            .findByUsername(request.getUsername())
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "用户名或密码错误"));
    if (!user.isEnabled() || !encoder.matches(request.getPassword(), user.getPasswordHash())) {
      throw new ApiException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "用户名或密码错误");
    }
    return new LoginResponse(jwt.issue(user.getUsername(), user.getRole().name()), toProfile(user));
  }

  @GetMapping("/me")
  public UserProfile me(Principal principal) {
    AppUser user =
        users
            .findByUsername(principal.getName())
            .orElseThrow(() -> ApiException.notFound("用户"));
    return toProfile(user);
  }

  @PostMapping("/password")
  public void changePassword(Principal principal, @Valid @RequestBody PasswordRequest request) {
    AppUser user =
        users.findByUsername(principal.getName()).orElseThrow(() -> ApiException.notFound("用户"));
    if (!encoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
      throw ApiException.badRequest("当前密码不正确");
    }
    user.setPasswordHash(encoder.encode(request.getNewPassword()));
    users.save(user);
  }

  private UserProfile toProfile(AppUser user) {
    return new UserProfile(user.getUsername(), user.getDisplayName(), user.getRole().name());
  }

  @Data
  public static class LoginRequest {
    @NotBlank private String username;
    @NotBlank private String password;
  }

  @Data
  public static class PasswordRequest {
    @NotBlank private String currentPassword;
    @NotBlank private String newPassword;
  }

  public record LoginResponse(String token, UserProfile user) {}

  public record UserProfile(String username, String displayName, String role) {}
}
