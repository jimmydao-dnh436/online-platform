package com.project.online_platform.pkg.exception;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Last-resort advice for errors that Spring MVC raises before or around a controller (no route, wrong method,
 * wrong media type, missing parameter). Without it Boot answers with its default error JSON, which has no
 * {@code code}, so clients cannot branch on these failures like they do on the others. Go equivalent: the
 * custom {@code NotFound} and {@code MethodNotAllowed} handlers of a router.
 * <p>
 * It is unscoped and has the lowest precedence, so any handler of the module advices wins. It only declares
 * exception types the two existing advices ({@link GlobalExceptionHandler} and the scoped
 * {@code shared.error.ApiExceptionHandler}) do not handle, so their codes are never changed. Malformed JSON and
 * wrong parameter types are deliberately absent: those two advices already map them to
 * {@code VALIDATION_ERROR}, and a second code for the same failure would break the published contract.
 * A failed constraint on a single controller parameter ({@code @RequestParam @Positive int size}, a path variable) is
 * raised as {@link HandlerMethodValidationException}, which neither advice handles, so it is answered here with the
 * same {@code VALIDATION_ERROR} code and {@code errors} map as a failed request body.
 * The shape ({@code type}, {@code title}, {@code status}, {@code detail}, {@code instance}, {@code code})
 * matches the scoped advice.
 */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class FrameworkExceptionHandler {

    /** 404 NOT_FOUND: no controller mapping, or no static resource, for the path. */
    @ExceptionHandler({ NoResourceFoundException.class, NoHandlerFoundException.class })
    ProblemDetail handleNotFound(Exception ex, HttpServletRequest request) {
        return problem(HttpStatus.NOT_FOUND, "NOT_FOUND", "No resource found for this path", request);
    }

    /** 405 METHOD_NOT_ALLOWED: the path exists but not for this HTTP method. */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ProblemDetail handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        return problem(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED",
                "This HTTP method is not supported for this path", request);
    }

    /** 415 UNSUPPORTED_MEDIA_TYPE: the request Content-Type is not accepted by the endpoint. */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ProblemDetail handleUnsupportedMediaType(HttpMediaTypeNotSupportedException ex, HttpServletRequest request) {
        return problem(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE",
                "The request content type is not supported", request);
    }

    /** 400 MISSING_PARAMETER: a required query parameter is absent. The name is safe to echo; it is part of the API. */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    ProblemDetail handleMissingParameter(MissingServletRequestParameterException ex, HttpServletRequest request) {
        return problem(HttpStatus.BAD_REQUEST, "MISSING_PARAMETER",
                "Required parameter '" + ex.getParameterName() + "' is missing", request);
    }

    /**
     * 400 VALIDATION_ERROR (with {@code errors}): a constraint on a controller parameter failed (Spring 6.1+ method
     * validation). Same code and shape as a failed {@code @Valid} body, so clients handle one validation error.
     * The map is parameter name (or body field) to the first message; only the messages declared on the constraint
     * are echoed, never the rejected value.
     */
    @ExceptionHandler(HandlerMethodValidationException.class)
    ProblemDetail handleMethodValidation(HandlerMethodValidationException ex, HttpServletRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (ParameterValidationResult result : ex.getParameterValidationResults()) {
            if (result instanceof ParameterErrors beanErrors) {
                beanErrors.getFieldErrors().forEach(fe -> errors.putIfAbsent(fe.getField(),
                        fe.getDefaultMessage() == null ? "is invalid" : fe.getDefaultMessage()));
            } else {
                String name = result.getMethodParameter().getParameterName();
                String message = result.getResolvableErrors().stream()
                        .map(error -> error.getDefaultMessage())
                        .filter(m -> m != null)
                        .findFirst().orElse("is invalid");
                errors.putIfAbsent(name == null ? "parameter" : name, message);
            }
        }
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Validation failed", request);
        pd.setProperty("errors", errors);
        return pd;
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
