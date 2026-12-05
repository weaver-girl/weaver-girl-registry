package io.github.weavergirl.registry.audit;

import io.github.weavergirl.registry.common.PageResponse;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/audit")
public class AuditController {

  private final AuditLogRepository repository;

  public AuditController(AuditLogRepository repository) {
    this.repository = repository;
  }

  @GetMapping
  public PageResponse<AuditView> list(
      @RequestParam(required = false) String action,
      @RequestParam(required = false) String targetType,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    Pageable pageable = PageRequest.of(page, Math.min(size, 200));
    return PageResponse.of(
        repository.search(blankToNull(action), blankToNull(targetType), pageable),
        AuditView::of);
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }

  public record AuditView(
      Long id,
      String actor,
      String actorType,
      String action,
      String targetType,
      String targetId,
      String targetLabel,
      String detail,
      String ip,
      java.time.Instant createdAt) {
    static AuditView of(AuditLog log) {
      return new AuditView(
          log.getId(),
          log.getActor(),
          log.getActorType(),
          log.getAction(),
          log.getTargetType(),
          log.getTargetId(),
          log.getTargetLabel(),
          log.getDetail(),
          log.getIp(),
          log.getCreatedAt());
    }
  }
}
