package com.project.online_platform.shared.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandler;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Gives a 403 produced by Spring Security (for example {@code @PreAuthorize("hasAuthority('category:manage')")})
 * the same body shape as every other API error: RFC 9457 Problem Details with a machine-readable {@code code}.
 * <p>
 * Why it is needed: method security throws {@link AccessDeniedException} from inside the controller call, and no
 * {@code @RestControllerAdvice} handles it, so it travels up to the security filter chain, whose default handler
 * answers 403 with an EMPTY body. A client then has no {@code code} to switch on (CLAUDE.md requires one).
 * Go equivalent: the authorisation middleware writing the JSON error itself instead of a bare
 * {@code w.WriteHeader(403)}.
 * <p>
 * Only 403 is affected: a missing, bad or expired token never reaches this class (the authentication entry point
 * answers 401 as before). The default bearer-token handler still runs first, so its {@code WWW-Authenticate}
 * header is kept.
 */
class ProblemAccessDeniedHandler implements AccessDeniedHandler {

    /** Stable machine-readable code of this error. */
    static final String CODE = "ACCESS_DENIED";

    private final AccessDeniedHandler bearerDefault = new BearerTokenAccessDeniedHandler();

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
            AccessDeniedException accessDeniedException) throws IOException, ServletException {
        // Sets the 403 status (and the WWW-Authenticate header for bearer-token callers); writes no body.
        bearerDefault.handle(request, response, accessDeniedException);

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        // The body is a fixed literal on purpose: no request data is echoed, so there is nothing to escape and
        // the exception message (which names the failed expression) is never leaked to the client.
        // JSON is UTF-8 by definition, so bytes are written and no charset parameter is added to the media type,
        // which keeps the header identical to the one the other Problem Details responses carry.
        String body = "{\"type\":\"about:blank\",\"title\":\"Forbidden\",\"status\":403,"
                + "\"detail\":\"You do not have permission to perform this action\",\"code\":\"" + CODE + "\"}";
        response.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
    }
}
