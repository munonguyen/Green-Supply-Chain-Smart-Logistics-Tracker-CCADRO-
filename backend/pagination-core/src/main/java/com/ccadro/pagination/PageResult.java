package com.ccadro.pagination;

import java.util.*;
import java.util.function.Function;

public record PageResult<T>(List<T> content, int page, int size, Long totalElements, Long totalPages, boolean hasNext) {
    public PageResult {
        content = List.copyOf(content);
    }

    public static <T> PageResult<T> of(List<T> rows, PageInput input, long total) {
        input.validate();
        long pages = total / input.getSize() + (total % input.getSize() == 0 ? 0 : 1);
        return new PageResult<>(
                rows, input.getPage(), input.getSize(), total, pages, (long) input.getPage() + 1 < pages);
    }

    public boolean totalExact() {
        return totalElements != null;
    }

    public static <T> PageResult<T> slice(List<T> rows, PageInput input) {
        input.validate();
        boolean next = rows.size() > input.getSize();
        return new PageResult<>(
                rows.subList(0, Math.min(rows.size(), input.getSize())),
                input.getPage(),
                input.getSize(),
                null,
                null,
                next);
    }

    public <R> PageResult<R> map(Function<? super T, ? extends R> mapper) {
        List<R> rows = new ArrayList<>();
        for (T value : content) rows.add(mapper.apply(value));
        return new PageResult<>(rows, page, size, totalElements, totalPages, hasNext);
    }
}
