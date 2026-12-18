package com.ccadro.carbon.exception;

import java.util.Map;

import jakarta.validation.ConstraintViolation;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.ccadro.carbon.dto.ApiResponse;

import lombok.extern.slf4j.Slf4j;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    private static final String MIN_ATTRIBUTE = "min";

    @ExceptionHandler({
        org.springframework.dao.PessimisticLockingFailureException.class,
        org.springframework.dao.DataIntegrityViolationException.class
    })
    public ResponseEntity<ApiResponse<Object>> conflict(Exception error) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.builder()
                        .code(409)
                        .message("Dữ liệu đã thay đổi; tải lại trước khi gửi tiếp")
                        .build());
    }

    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public ResponseEntity<ApiResponse<Object>> handleStatus(org.springframework.web.server.ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode())
                .body(ApiResponse.builder()
                        .code(ex.getStatusCode().value())
                        .message(ex.getReason())
                        .build());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Object>> handleInput(IllegalArgumentException ex) {
        return ResponseEntity.unprocessableEntity()
                .body(ApiResponse.builder().code(1400).message(ex.getMessage()).build());
    }

    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Object>> handleUnreadable(
            org.springframework.http.converter.HttpMessageNotReadableException ex) {
        Throwable cause = ex.getMostSpecificCause();
        String reason = cause instanceof IllegalArgumentException
                ? cause.getMessage()
                : "Dữ liệu không hợp lệ; kiểm tra kiểu và phạm vi các trường";
        return ResponseEntity.unprocessableEntity()
                .body(ApiResponse.builder().code(1400).message(reason).build());
    }

    @ExceptionHandler(AppException.class)
    public ResponseEntity<ApiResponse<Object>> handleAppException(AppException ex) {
        ErrorCode errorCode = ex.getErrorCode();
        log.warn("AppException [code={}]: {}", errorCode.getCode(), ex.getMessage());

        ApiResponse<Object> response = ApiResponse.builder()
                .code(errorCode.getCode())
                .message(ex.getMessage() != null ? ex.getMessage() : errorCode.getMessage())
                .build();

        return ResponseEntity.status(errorCode.getStatusCode()).body(response);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse<Object>> handleResourceNotFound(ResourceNotFoundException ex) {
        log.warn("ResourceNotFoundException: {}", ex.getMessage());
        ApiResponse<Object> response = ApiResponse.builder()
                .code(HttpStatus.NOT_FOUND.value())
                .message(ex.getMessage())
                .build();
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    @ExceptionHandler(BusinessRuleViolationException.class)
    public ResponseEntity<ApiResponse<Object>> handleBusinessRuleViolation(BusinessRuleViolationException ex) {
        log.warn("BusinessRuleViolationException: {}", ex.getMessage());
        ApiResponse<Object> response = ApiResponse.builder()
                .code(HttpStatus.UNPROCESSABLE_ENTITY.value())
                .message(ex.getMessage())
                .build();
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(response);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Object>> handleValidation(MethodArgumentNotValidException ex) {
        FieldError fieldError = ex.getFieldError();
        String enumKey = fieldError != null ? fieldError.getDefaultMessage() : null;

        ErrorCode errorCode = ErrorCode.INVALID_REQUEST_ARGUMENT;
        Map<String, Object> attributes = null;

        if (enumKey != null) {
            try {
                errorCode = ErrorCode.valueOf(enumKey);
                ConstraintViolation<?> constraintViolation =
                        ex.getBindingResult().getAllErrors().get(0).unwrap(ConstraintViolation.class);
                attributes = constraintViolation.getConstraintDescriptor().getAttributes();
            } catch (Exception e) {
                log.debug("Validation message is not an ErrorCode enum name: {}", enumKey);
            }
        }

        String message = (attributes != null && errorCode.getMessage().contains("{" + MIN_ATTRIBUTE + "}"))
                ? errorCode
                        .getMessage()
                        .replace("{" + MIN_ATTRIBUTE + "}", String.valueOf(attributes.get(MIN_ATTRIBUTE)))
                : (fieldError != null
                        ? fieldError.getField() + ": " + fieldError.getDefaultMessage()
                        : errorCode.getMessage());

        log.warn("Validation error: {}", message);

        ApiResponse<Object> response =
                ApiResponse.builder().code(errorCode.getCode()).message(message).build();

        return ResponseEntity.status(errorCode.getStatusCode()).body(response);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Object>> handleUnhandledException(Exception ex) {
        log.error("Unhandled exception: ", ex);
        ApiResponse<Object> response = ApiResponse.builder()
                .code(ErrorCode.UNCATEGORIZED_EXCEPTION.getCode())
                .message(ErrorCode.UNCATEGORIZED_EXCEPTION.getMessage())
                .build();
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }
}
