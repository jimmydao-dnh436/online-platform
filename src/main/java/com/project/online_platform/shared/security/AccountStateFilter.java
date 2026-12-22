package com.project.online_platform.shared.security;

import java.io.IOException;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.project.online_platform.shared.security.jwt.JwtUtils;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Rejects an access token whose signature is valid but whose account no longer allows it. It runs right after
 * {@code BearerTokenAuthenticationFilter} (think of a second HTTP middleware that runs after the one that
 * verified the JWT), so it sees the verified token in the {@code SecurityContext}.
 * <ul>
 * <li>account missing or soft-deleted, {@code ver} claim absent or different from the stored session version:
 * {@code 401 TOKEN_REVOKED};</li>
 * <li>account locked: {@code 401 ACCOUNT_LOCKED}.</li>
 * </ul>
 * The state is read from the database on every authenticated request (see {@link AccountSessionLookup}). A
 * request without a bearer token (a guest) carries no {@code JwtAuthenticationToken}, so it passes untouched.
 * The public POST auth routes are skipped, so a client holding a revoked token can still log in, refresh or
 * log out. If the lookup throws (database down), the exception propagates: the request must not be let through.
 */
@Component
public class AccountStateFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AccountStateFilter.class);

    static final String TOKEN_REVOKED = "TOKEN_REVOKED";
    static final String ACCOUNT_LOCKED = "ACCOUNT_LOCKED";

    /** The same list that SecurityConfig opens with permitAll, so the two cannot drift apart. */
    private static final Set<String> PUBLIC_POST_PATHS = Set.of(SecurityConfig.PUBLIC_POST_ENDPOINTS);

    private final AccountSessionLookup sessions;

    public AccountStateFilter(AccountSessionLookup sessions) {
        this.sessions = sessions;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return false;
        }
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return PUBLIC_POST_PATHS.contains(path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken auth)) {
            chain.doFilter(request, response);
            return;
        }

        String rejection = rejectionCode(auth.getToken());
        if (rejection == null) {
            chain.doFilter(request, response);
            return;
        }
        reject(response, rejection);
    }

    /** @return the error code to answer with, or {@code null} when the token may proceed */
    private String rejectionCode(Jwt jwt) {
        UUID userId = parseUserId(jwt.getSubject());
        if (userId == null) {
            return TOKEN_REVOKED;
        }
        // Not caught on purpose: a lookup failure must not turn into "token accepted".
        AccountSession session = sessions.find(userId).orElse(null);
        if (session == null || !versionMatches(jwt.getClaim(JwtUtils.VERSION_CLAIM), session.authVersion())) {
            return TOKEN_REVOKED;
        }
        return session.locked() ? ACCOUNT_LOCKED : null;
    }

    private static UUID parseUserId(String subject) {
        try {
            return subject == null ? null : UUID.fromString(subject);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** A token minted before this claim existed, or with a non-numeric value, never matches. */
    private static boolean versionMatches(Object claim, int stored) {
        return claim instanceof Number number && number.doubleValue() == stored;
    }

    private void reject(HttpServletResponse response, String code) throws IOException {
        // Drop the authentication so nothing later in this request treats the caller as logged in.
        SecurityContextHolder.clearContext();
        log.debug("Access token rejected: {}", code);
        String detail = TOKEN_REVOKED.equals(code)
                ? "Access token is no longer valid. Sign in again."
                : "Account is locked.";
        // ERROR 401 TOKEN_REVOKED / ACCOUNT_LOCKED: written here because the filter runs before the controller advice.
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\"");
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"Unauthorized\",\"status\":401,"
                + "\"detail\":\"" + detail + "\",\"code\":\"" + code + "\"}");
    }
}
