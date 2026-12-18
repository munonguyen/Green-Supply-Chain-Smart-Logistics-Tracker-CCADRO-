package com.ccadro.identity.validation;

import java.nio.charset.StandardCharsets;

import com.ccadro.identity.exception.AppException;
import com.ccadro.identity.exception.ErrorCode;

/** Shared policy for newly chosen credentials; login still accepts existing passwords. */
public final class PasswordPolicy {
    public static final String MESSAGE = "Mật khẩu cần ít nhất 12 ký tự và không quá 72 byte UTF-8.";

    private PasswordPolicy() {}

    public static boolean accepts(String value) {
        return value != null
                && value.codePointCount(0, value.length()) >= 12
                && !value.isBlank()
                && value.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    public static void require(String value) {
        if (!accepts(value)) throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, MESSAGE);
    }
}
