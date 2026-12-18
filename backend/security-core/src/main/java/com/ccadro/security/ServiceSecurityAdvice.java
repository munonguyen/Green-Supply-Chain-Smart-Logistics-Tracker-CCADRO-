package com.ccadro.security;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ServiceSecurityAdvice {
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ServiceSecurityErrors.ErrorBody> denied(AccessDeniedException error) {
        return ResponseEntity.status(403)
                .body(new ServiceSecurityErrors.ErrorBody(1003, "Bạn không có quyền thực hiện thao tác này"));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ServiceSecurityErrors.ErrorBody> invalidRequest(Exception error) {
        return ResponseEntity.badRequest()
                .body(new ServiceSecurityErrors.ErrorBody(1004, "Dữ liệu yêu cầu không hợp lệ"));
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ServiceSecurityErrors.ErrorBody> invalidParameter(HandlerMethodValidationException error) {
        return ResponseEntity.status(error.getStatusCode())
                .body(new ServiceSecurityErrors.ErrorBody(1004, "Dữ liệu yêu cầu không hợp lệ"));
    }
}
