package com.project.online_platform.shared.security;

import java.security.Principal;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.project.online_platform.shared.error.ApiException;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Who is calling. Contract with the auth module (docs/api/auth-api.md, section 2): the access token
 * {@code sub} claim is the user id (UUID) and the {@code roles} claim maps to {@code ROLE_USER} /
 * {@code ROLE_ADMIN}, so {@link Principal#getName()} is the user id and
 * {@link HttpServletRequest#isUserInRole(String)} answers the platform role.
 */
@Component
public class CurrentUserProvider {

    public UUID requireUserId(HttpServletRequest request) {
        Principal principal = request.getUserPrincipal();
        if (principal == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentication is required");
        }
        return parse(principal.getName());
    }

    /** Platform role ADMIN (FR-ACC-11). Checked again here so admin services never rely only on URL rules. */
    public boolean isAdmin(HttpServletRequest request) {
        return request.isUserInRole("ADMIN");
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
