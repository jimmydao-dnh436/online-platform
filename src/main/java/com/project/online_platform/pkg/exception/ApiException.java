package com.project.online_platform.pkg.exception;

import org.springframework.http.HttpStatus;

/**
 * A business error that the API reports to the client as an HTTP error with a machine-readable code.
 * Domain code throws it; {@link GlobalExceptionHandler} turns it into a {@code ProblemDetail} response,
 * so controllers never build error responses by hand.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    /**
     * @param status  HTTP status of the response
     * @param code    stable identifier clients can switch on, e.g. {@code EMAIL_ALREADY_EXISTS}
     * @param message human-readable explanation, safe to show to the client
     */
    public ApiException(HttpStatus status, String code, String message) {
        // Stack trace disabled: these are expected outcomes (wrong password, duplicate email),
        // and capturing a trace for each one costs time and fills the logs with noise.
        super(message, null, false, false);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
