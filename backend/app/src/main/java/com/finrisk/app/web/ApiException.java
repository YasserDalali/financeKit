package com.finrisk.app.web;

import org.springframework.http.HttpStatus;

/** Maps to the spec's Error body. Throw the static factories, never a raw status. */
public class ApiException extends RuntimeException {
    public final HttpStatus status;
    public final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static ApiException notFound(String what) { return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", what + " not found"); }
    public static ApiException conflict(String msg) { return new ApiException(HttpStatus.CONFLICT, "CONFLICT", msg); }
    public static ApiException invalid(String msg) { return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", msg); }
    public static ApiException notApplicable(String msg) { return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "NOT_APPLICABLE", msg); }
    public static ApiException unavailable(String msg) { return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DATA_UNAVAILABLE", msg); }
}
