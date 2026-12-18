package com.ccadro.pagination;

import java.util.Map;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Preserve protocol errors before each service's last-resort 500 handler. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class HttpRequestAdvice {
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> malformedBody(HttpMessageNotReadableException error) {
        return ResponseEntity.badRequest().body(Map.of("code", 1004, "message", "Nội dung yêu cầu không hợp lệ."));
    }

    @ExceptionHandler({
        HttpRequestMethodNotSupportedException.class,
        HttpMediaTypeNotSupportedException.class,
        HttpMediaTypeNotAcceptableException.class,
        org.springframework.web.servlet.resource.NoResourceFoundException.class,
        org.springframework.web.servlet.NoHandlerFoundException.class,
        ServletRequestBindingException.class,
        ErrorResponseException.class
    })
    public ResponseEntity<Map<String, Object>> protocol(Exception error) {
        ErrorResponse response = (ErrorResponse) error;
        int status = response.getStatusCode().value();
        return ResponseEntity.status(status)
                .headers(response.getHeaders())
                .body(Map.of(
                        "code",
                        1000 + status,
                        "message",
                        org.springframework.http.HttpStatus.valueOf(status).getReasonPhrase()));
    }
}
