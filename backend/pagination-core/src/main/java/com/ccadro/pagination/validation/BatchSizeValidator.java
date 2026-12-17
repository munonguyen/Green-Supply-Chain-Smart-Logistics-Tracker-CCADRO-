package com.ccadro.pagination.validation;

import java.util.Collection;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class BatchSizeValidator {
    private BatchSizeValidator() {}

    public static void requireAtMost(Collection<?> values, int maximum, String message) {
        if (values != null && values.size() > maximum)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
