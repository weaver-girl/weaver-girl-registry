package io.github.weavergirl.registry.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "registry")
public class RegistryProperties {

  private Jwt jwt = new Jwt();
  private String storageRoot = "./data/artifacts";
  private String supportedApiVersion = "1.0.0";
  private String latestAgentVersion = "1.0.0";
  private Github github = new Github();
  private Bootstrap bootstrap = new Bootstrap();
  private String corsAllowedOrigins =
      "http://localhost:5173,http://localhost:4173";
  private Scheduling scheduling = new Scheduling();

  @Data
  public static class Jwt {
    private String secret = "";
    private String ttl = "12h";
  }

  @Data
  public static class Github {
    private String token = "";
    private String apiUrl = "https://api.github.com";
  }

  @Data
  public static class Bootstrap {
    private String adminUsername = "admin";
    private String adminPassword = "";
    private boolean seedBuiltinCatalog = true;
    private boolean seedSamplePlugins = true;
  }

  @Data
  public static class Scheduling {
    private boolean enabled = true;
  }
}
