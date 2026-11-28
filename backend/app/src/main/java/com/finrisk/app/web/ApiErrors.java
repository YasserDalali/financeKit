package com.finrisk.app.web;

import com.finrisk.api.model.Error;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;
import java.util.Map;

@RestControllerAdvice(basePackages = "com.finrisk.app")
public class ApiErrors {

    public static ResponseEntity<Error> body(HttpStatus status, String code, String message, Map<String, Object> details) {
        Error e = new Error().code(Error.CodeEnum.fromValue(code)).message(message);
        if (details != null) e.setDetails(details);
        return ResponseEntity.status(status).body(e);
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Error> api(ApiException ex) {
        return body(ex.status, ex.code, ex.getMessage(), null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Error> invalid(MethodArgumentNotValidException ex) {
        List<Map<String, String>> fields = ex.getBindingResult().getFieldErrors().stream()
                .map(f -> Map.of("field", f.getField(), "message", String.valueOf(f.getDefaultMessage()))).toList();
        return body(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Validation failed", Map.of("fields", fields));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            HandlerMethodValidationException.class, ConstraintViolationException.class, IllegalArgumentException.class, org.springframework.web.multipart.MaxUploadSizeExceededException.class,
            java.time.DateTimeException.class})
    ResponseEntity<Error> badRequest(Exception ex) {
        return body(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid request", null);
    }
}
