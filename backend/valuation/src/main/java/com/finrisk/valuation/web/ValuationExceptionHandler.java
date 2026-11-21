package com.finrisk.valuation.web;

import com.finrisk.valuation.application.TickerNotFoundException;
import com.finrisk.valuation.application.ValuationNotApplicableException;
import com.finrisk.valuation.domain.InsufficientPeerDataException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;
import java.util.Map;

/** Valuation's own error mapping. Highest precedence so the generic handlers in other modules do not take over. */
@RestControllerAdvice(assignableTypes = ValuationController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ValuationExceptionHandler {

    public record ApiError(String code, String message, Map<String, Object> details) {}

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> invalidFields(MethodArgumentNotValidException ex) {
        List<Map<String, String>> fields = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> Map.of("field", e.getField(), "message", e.getDefaultMessage() == null ? "" : e.getDefaultMessage()))
                .toList();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiError("VALIDATION_ERROR", "Validation failed", Map.of("fields", fields)));
    }

    @ExceptionHandler({IllegalArgumentException.class, HttpMessageNotReadableException.class})
    ResponseEntity<ApiError> badRequest(Exception ex) {
        String message = ex instanceof HttpMessageNotReadableException ? "Malformed JSON request body" : ex.getMessage();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ApiError("VALIDATION_ERROR", message, Map.of()));
    }

    @ExceptionHandler(TickerNotFoundException.class)
    ResponseEntity<ApiError> tickerNotFound(TickerNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiError("TICKER_NOT_FOUND", ex.getMessage(), Map.of()));
    }

    @ExceptionHandler({ValuationNotApplicableException.class, InsufficientPeerDataException.class})
    ResponseEntity<ApiError> notApplicable(RuntimeException ex) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(new ApiError("NOT_APPLICABLE", ex.getMessage(), Map.of()));
    }
}
