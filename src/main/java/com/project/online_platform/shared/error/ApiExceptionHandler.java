package com.project.online_platform.shared.error;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Error format of the Learning, Administration, Course, Interaction, Assessment, Offline and Accessibility
 * controllers, identical to docs/api/auth-api.md: {@code type=about:blank}, title, status, detail, instance,
 * {@code code}; validation errors add an {@code errors} map (field -> message).
 * <p>
 * Scoped with {@code basePackages} so it never competes with the handler of another module: the {@code user}
 * module keeps its own {@code pkg.exception.ApiException} and the unscoped
 * {@code pkg.exception.GlobalExceptionHandler}. This advice has the highest precedence, so inside the packages
 * below it answers first; elsewhere the pkg handler is still the one that applies.
 * A module that wants the same format adds its package here.
 */
@RestControllerAdvice(basePackages = {
        "com.project.online_platform.learning",
        "com.project.online_platform.admin",
        "com.project.online_platform.course",
        "com.project.online_platform.interaction",
        "com.project.online_platform.assessment",
        "com.project.online_platform.offline",
        "com.project.online_platform.accessibility" })
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ApiExceptionHandler {

    @ExceptionHandler(ApiException.class)
    public ProblemDetail handleApi(ApiException ex, HttpServletRequest request) {
        ProblemDetail pd = problem(ex.getStatus(), ex.getCode(), ex.getMessage(), request);
        ex.getProperties().forEach(pd::setProperty);
        return pd;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Validation failed", request);
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(fe -> errors.putIfAbsent(fe.getField(),
                fe.getDefaultMessage() == null ? "is invalid" : fe.getDefaultMessage()));
        pd.setProperty("errors", errors);
        return pd;
    }

    @ExceptionHandler({ HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class })
    public ProblemDetail handleBadInput(Exception ex, HttpServletRequest request) {
        return problem(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Malformed request body or parameter", request);
    }

    /**
     * Two requests changed the same row at once: a stale version, or a unique key taken by the other request
     * (for example the first progress row of a lesson).
     */
    @ExceptionHandler({ OptimisticLockingFailureException.class, DataIntegrityViolationException.class })
    public ProblemDetail handleConcurrentUpdate(Exception ex, HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, "CONCURRENT_UPDATE",
                "The data was changed by another request, please retry", request);
    }

    private static ProblemDetail problem(HttpStatus status, String code, String detail, HttpServletRequest request) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(URI.create("about:blank"));
        pd.setTitle(status.getReasonPhrase());
        pd.setInstance(URI.create(request.getRequestURI()));
        pd.setProperty("code", code);
        return pd;
    }
}
