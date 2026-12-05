package io.github.weavergirl.registry.common;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Page;

/** Envelope for list endpoints so clients do not depend on Spring's page JSON shape. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageResponse<T> {

  private List<T> items;
  private long total;
  private int page;
  private int size;

  public static <T> PageResponse<T> of(Page<T> page) {
    return new PageResponse<T>(page.getContent(), page.getTotalElements(), page.getNumber(), page.getSize());
  }

  public static <T, R> PageResponse<R> of(Page<T> page, java.util.function.Function<T, R> mapper) {
    return new PageResponse<R>(
        page.getContent().stream().map(mapper).toList(),
        page.getTotalElements(),
        page.getNumber(),
        page.getSize());
  }
}
