package com.project.online_platform.pkg.exception;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Central place that converts exceptions into RFC 9457 problem responses with an extra {@code code} property.
 * Only errors raised inside controllers reach this class; authentication failures happen earlier,
 * in the security filter chain, and are not handled here.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final String VALIDATION_ERROR = "VALIDATION_ERROR";

    /**
     * Any business error thrown by a service (see AuthErrors). Status and code come from the exception:
     * 409 EMAIL_ALREADY_EXISTS, 409 USERNAME_ALREADY_EXISTS, 401 INVALID_CREDENTIALS, 403 ACCOUNT_LOCKED.
     */
    @ExceptionHandler(ApiException.class)
    ProblemDetail handleApiException(ApiException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(ex.getStatus(), ex.getMessage());
        problem.setProperty("code", ex.getCode());
        return problem;
    }

    /** 400 VALIDATION_ERROR (with {@code errors}): Bean Validation failed on a {@code @Valid} request body; reports one message per field. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        // A field can break several rules at once (blank and wrong pattern); the first message is enough.
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Validation failed");
        problem.setProperty("code", VALIDATION_ERROR);
        problem.setProperty("errors", errors);
        return problem;
    }

    /** 400 VALIDATION_ERROR (no {@code errors}): the body is missing or is not valid JSON, so it never reached validation. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail handleUnreadableBody(HttpMessageNotReadableException ex) {
        // The exception message can quote parts of the parser internals, so it is not echoed to the client.
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Malformed request body");
        problem.setProperty("code", VALIDATION_ERROR);
        return problem;
    }
}
