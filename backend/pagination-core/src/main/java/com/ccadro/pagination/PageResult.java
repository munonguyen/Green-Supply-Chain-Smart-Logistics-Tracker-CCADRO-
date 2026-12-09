package com.ccadro.pagination;

import java.util.*;
import java.util.function.Function;

public record PageResult<T>(
    List<T> content, int page, int size, long totalElements, long totalPages, boolean hasNext) {
  public PageResult {
    content = List.copyOf(content);
  }

  public static <T> PageResult<T> of(List<T> rows, PageInput input, long total) {
    input.validate();
    long pages = total / input.getSize() + (total % input.getSize() == 0 ? 0 : 1);
    return new PageResult<>(
        rows, input.getPage(), input.getSize(), total, pages, (long) input.getPage() + 1 < pages);
  }

  public <R> PageResult<R> map(Function<? super T, ? extends R> mapper) {
    List<R> rows = new ArrayList<>();
    for (T value : content) rows.add(mapper.apply(value));
    return new PageResult<>(rows, page, size, totalElements, totalPages, hasNext);
  }
}
