package io.github.weavergirl.registry.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/**
 * Serves the built console from {@code classpath:/static/} (the frontend build is copied there
 * during packaging) and falls back to {@code index.html} for client-side routes, so a single jar
 * runs both halves. Unknown {@code /api/**} paths still 404 instead of returning HTML.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

  @Override
  public void addResourceHandlers(ResourceHandlerRegistry registry) {
    registry
        .addResourceHandler("/**")
        .addResourceLocations("classpath:/static/")
        .resourceChain(true)
        .addResolver(
            new PathResourceResolver() {
              @Override
              protected Resource getResource(String resourcePath, Resource location) throws IOException {
                Resource requested = location.createRelative(resourcePath);
                if (requested.exists() && requested.isReadable()) {
                  return requested;
                }
                if (resourcePath.startsWith("api/")
                    || resourcePath.startsWith("actuator/")
                    || resourcePath.startsWith("v3/")
                    || resourcePath.startsWith("swagger-ui")) {
                  return null;
                }
                Resource index = location.createRelative("index.html");
                return index.exists() ? index : null;
              }
            });
  }

  /** Where the console build lives, for the startup log line. */
  public static String describeStaticLocation() {
    Path dev = Path.of("../frontend/dist");
    return Files.isDirectory(dev) ? dev.toAbsolutePath().toString() : "classpath:/static";
  }
}
