package com.project.online_platform.pkg.exception;

import java.net.URI;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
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

    private static ProblemDetail problem(HttpStatus status, String code, String detail, HttpServletRequest request) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(URI.create("about:blank"));
        pd.setTitle(status.getReasonPhrase());
        pd.setInstance(URI.create(request.getRequestURI()));
        pd.setProperty("code", code);
        return pd;
    }
}
