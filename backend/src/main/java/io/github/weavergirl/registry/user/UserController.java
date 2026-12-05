package io.github.weavergirl.registry.user;

import io.github.weavergirl.registry.common.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {

  private final AppUserRepository users;
  private final PasswordEncoder encoder;

  public UserController(AppUserRepository users, PasswordEncoder encoder) {
    this.users = users;
    this.encoder = encoder;
  }

  @GetMapping
  @PreAuthorize("hasRole('ADMIN')")
  public List<UserView> list() {
    return users.findAll().stream().map(UserView::of).toList();
  }

  @PostMapping
  @PreAuthorize("hasRole('ADMIN')")
  public UserView create(@Valid @RequestBody CreateUserRequest request) {
    if (users.existsByUsername(request.getUsername())) {
      throw ApiException.conflict("用户名已存在");
    }
    AppUser user = new AppUser();
    user.setUsername(request.getUsername());
    user.setDisplayName(
        request.getDisplayName() == null || request.getDisplayName().isBlank()
            ? request.getUsername()
            : request.getDisplayName());
    user.setRole(request.getRole());
    user.setPasswordHash(encoder.encode(request.getPassword()));
    return UserView.of(users.save(user));
  }

  @PatchMapping("/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  public UserView update(@PathVariable Long id, @RequestBody UpdateUserRequest request) {
    AppUser user = users.findById(id).orElseThrow(() -> ApiException.notFound("用户"));
    if (request.getRole() != null) {
      user.setRole(request.getRole());
    }
    if (request.getEnabled() != null) {
      user.setEnabled(request.getEnabled());
    }
    if (request.getPassword() != null && !request.getPassword().isBlank()) {
      user.setPasswordHash(encoder.encode(request.getPassword()));
    }
    return UserView.of(users.save(user));
  }

  public record UserView(Long id, String username, String displayName, String role, boolean enabled) {
    static UserView of(AppUser user) {
      return new UserView(
          user.getId(), user.getUsername(), user.getDisplayName(), user.getRole().name(), user.isEnabled());
    }
  }

  public static class CreateUserRequest {
    @NotBlank private String username;
    private String displayName;
    @NotNull private Role role = Role.VIEWER;
    @NotBlank private String password;

    public String getUsername() {
      return username;
    }

    public void setUsername(String username) {
      this.username = username;
    }

    public String getDisplayName() {
      return displayName;
    }

    public void setDisplayName(String displayName) {
      this.displayName = displayName;
    }

    public Role getRole() {
      return role;
    }

    public void setRole(Role role) {
      this.role = role;
    }

    public String getPassword() {
      return password;
    }

    public void setPassword(String password) {
      this.password = password;
    }
  }

  public static class UpdateUserRequest {
    private Role role;
    private Boolean enabled;
    private String password;

    public Role getRole() {
      return role;
    }

    public void setRole(Role role) {
      this.role = role;
    }

    public Boolean getEnabled() {
      return enabled;
    }

    public void setEnabled(Boolean enabled) {
      this.enabled = enabled;
    }

    public String getPassword() {
      return password;
    }

    public void setPassword(String password) {
      this.password = password;
    }
  }
}
