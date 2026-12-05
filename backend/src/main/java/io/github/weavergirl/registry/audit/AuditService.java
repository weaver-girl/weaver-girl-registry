package io.github.weavergirl.registry.audit;

import java.util.Map;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Records who changed what. Call from the service layer right after a successful change. */
@Slf4j
@Service
public class AuditService {

  private final AuditLogRepository repository;

  public AuditService(AuditLogRepository repository) {
    this.repository = repository;
  }

  @Transactional(propagation = Propagation.REQUIRED)
  public void record(String action, String targetType, Object targetId, String targetLabel, Map<String, ?> detail) {
    AuditLog entry = new AuditLog();
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    entry.setActor(auth == null ? "anonymous" : auth.getName());
    entry.setActorType(
        auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("SCOPE_write"))
            ? "token"
            : "user");
    entry.setAction(action);
    entry.setTargetType(targetType);
    entry.setTargetId(targetId == null ? null : String.valueOf(targetId));
    entry.setTargetLabel(truncate(targetLabel, 256));
    entry.setDetail(detail == null ? null : detail.toString());
    entry.setIp(clientIp());
    repository.save(entry);
  }

  public void record(String action, String targetType, Object targetId, String targetLabel) {
    record(action, targetType, targetId, targetLabel, Map.of());
  }

  private static String truncate(String value, int max) {
    if (value == null) {
      return null;
    }
    return value.length() <= max ? value : value.substring(0, max);
  }

  private static String clientIp() {
    if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
      HttpServletRequest request = attrs.getRequest();
      String forwarded = request.getHeader("X-Forwarded-For");
      if (forwarded != null && !forwarded.isBlank()) {
        return forwarded.split(",")[0].trim();
      }
      return request.getRemoteAddr();
    }
    return null;
  }
}
