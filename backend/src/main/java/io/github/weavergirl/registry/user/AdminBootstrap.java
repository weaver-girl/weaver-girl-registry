package io.github.weavergirl.registry.user;

import io.github.weavergirl.registry.config.RegistryProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the first admin on an empty database, so a fresh deployment is reachable. */
@Slf4j
@Component
public class AdminBootstrap implements ApplicationRunner {

  private final AppUserRepository users;
  private final PasswordEncoder encoder;
  private final RegistryProperties properties;

  public AdminBootstrap(AppUserRepository users, PasswordEncoder encoder, RegistryProperties properties) {
    this.users = users;
    this.encoder = encoder;
    this.properties = properties;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (users.count() > 0) {
      return;
    }
    String password = properties.getBootstrap().getAdminPassword();
    if (password == null || password.isBlank()) {
      password = "admin-" + Long.toHexString(System.nanoTime());
      log.warn(
          "No users exist and REGISTRY_ADMIN_PASSWORD is unset. Created admin '{}' with password '{}' — "
              + "change it after the first login.",
          properties.getBootstrap().getAdminUsername(),
          password);
    }
    AppUser admin = new AppUser();
    admin.setUsername(properties.getBootstrap().getAdminUsername());
    admin.setDisplayName("平台管理员");
    admin.setRole(Role.ADMIN);
    admin.setPasswordHash(encoder.encode(password));
    users.save(admin);
    log.info("Bootstrapped admin user '{}'", admin.getUsername());
  }
}
