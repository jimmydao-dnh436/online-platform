package com.project.online_platform.shared.security;

import java.security.Principal;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.project.online_platform.shared.error.ApiException;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Who is calling. Contract with the auth module (docs/api/auth-api.md, section 2): the access token
 * {@code sub} claim is the user id (UUID) and the {@code roles} claim maps to {@code ROLE_USER} /
 * {@code ROLE_ADMIN}, so {@link Principal#getName()} is the user id and
 * {@link HttpServletRequest#isUserInRole(String)} answers the platform role.
 * <p>
 * Local testing before the auth module is merged: set {@code app.dev.allow-user-id-header=true}
 * (never on staging or production) and send {@code X-User-Id: <uuid>} and optionally
 * {@code X-User-Role: ADMIN}. Both headers are ignored when the property is false (default).
 */
@Component
public class CurrentUserProvider {

    public static final String DEV_USER_HEADER = "X-User-Id";
    public static final String DEV_ROLE_HEADER = "X-User-Role";

    private final boolean allowDevHeaders;

    public CurrentUserProvider(@Value("${app.dev.allow-user-id-header:false}") boolean allowDevHeaders) {
        this.allowDevHeaders = allowDevHeaders;
    }

    public UUID requireUserId(HttpServletRequest request) {
        Principal principal = request.getUserPrincipal();
        if (principal != null) {
            return parse(principal.getName());
        }
        if (allowDevHeaders) {
            String header = request.getHeader(DEV_USER_HEADER);
            if (header != null && !header.isBlank()) {
                return parse(header.trim());
            }
        }
        throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentication is required");
    }

    /** Platform role ADMIN (FR-ACC-11). Checked again here so admin services never rely only on URL rules. */
    public boolean isAdmin(HttpServletRequest request) {
        if (request.isUserInRole("ADMIN")) {
            return true;
        }
        return allowDevHeaders && "ADMIN".equalsIgnoreCase(request.getHeader(DEV_ROLE_HEADER));
    }

    public void requireAdmin(HttpServletRequest request) {
        requireUserId(request);
        if (!isAdmin(request)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ADMIN_ONLY", "Only an administrator can do this");
        }
    }

    private static UUID parse(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "The token subject is not a user id");
        }
    }
}
