package com.ccadro.pagination;

import java.util.Map;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

@org.springframework.context.annotation.Import(HttpRequestAdvice.class)
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class PageRequestAdvice {
    @ExceptionHandler({
        org.springframework.dao.QueryTimeoutException.class,
        org.springframework.jdbc.CannotGetJdbcConnectionException.class
    })
    public ResponseEntity<Map<String, Object>> busy(Exception error) {
        return ResponseEntity.status(503)
                .header("Retry-After", "1")
                .body(Map.of("code", 1503, "message", "Hệ thống đang bận, vui lòng thử lại."));
    }

    @ExceptionHandler({
        org.springframework.dao.DataAccessException.class,
        org.springframework.transaction.CannotCreateTransactionException.class,
        jakarta.persistence.PersistenceException.class
    })
    public ResponseEntity<Map<String, Object>> database(RuntimeException error) {
        if (error instanceof org.springframework.dao.DataIntegrityViolationException) {
            return ResponseEntity.status(409)
                    .body(Map.of("code", 1409, "message", "Dữ liệu bị trùng hoặc xung đột ràng buộc."));
        }
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof java.sql.SQLException sql && sql.getErrorCode() == 3024
                    || cause instanceof org.springframework.dao.TransientDataAccessException
                    || cause instanceof org.springframework.jdbc.CannotGetJdbcConnectionException
                    || cause instanceof org.springframework.transaction.CannotCreateTransactionException
                    || cause instanceof jakarta.persistence.QueryTimeoutException) return busy(error);
        }
        return ResponseEntity.internalServerError().body(Map.of("code", 1500, "message", "Không thể đọc dữ liệu."));
    }

    @ExceptionHandler({
        BindException.class,
        MethodArgumentTypeMismatchException.class,
        MissingServletRequestParameterException.class
    })
    public ResponseEntity<Map<String, Object>> invalid(Exception error) {
        return ResponseEntity.badRequest()
                .body(Map.of("code", 1400, "message", "Tham số phân trang hoặc bộ lọc không hợp lệ."));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> status(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode())
                .headers(error.getHeaders())
                .body(Map.of(
                        "code",
                        1000 + error.getStatusCode().value(),
                        "message",
                        error.getReason() == null ? "Yêu cầu không hợp lệ" : error.getReason()));
    }
}
