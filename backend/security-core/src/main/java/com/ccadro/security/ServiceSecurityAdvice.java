package com.ccadro.security;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ServiceSecurityAdvice {
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ServiceSecurityErrors.ErrorBody> denied(AccessDeniedException error) {
        return ResponseEntity.status(403)
                .body(new ServiceSecurityErrors.ErrorBody(1003, "Bạn không có quyền thực hiện thao tác này"));
    }

    @ExceptionHandler({
        org.springframework.http.converter.HttpMessageNotReadableException.class,
        org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<ServiceSecurityErrors.ErrorBody> invalidRequest(Exception error) {
        return ResponseEntity.badRequest()
                .body(new ServiceSecurityErrors.ErrorBody(1004, "Dữ liệu yêu cầu không hợp lệ"));
    }
}
