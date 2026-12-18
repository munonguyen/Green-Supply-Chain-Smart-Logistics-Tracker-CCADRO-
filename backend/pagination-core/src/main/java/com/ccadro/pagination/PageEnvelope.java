package com.ccadro.pagination;

public record PageEnvelope<T>(int code, T result) {
    public static <T> PageEnvelope<T> of(T result) {
        return new PageEnvelope<>(1000, result);
    }
}
