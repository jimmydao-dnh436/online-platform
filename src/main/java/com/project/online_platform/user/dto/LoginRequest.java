package com.project.online_platform.user.dto;

import static com.project.online_platform.user.dto.AuthValidation.EMAIL_MAX_LENGTH;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/auth/login}.
 * The password is only checked for presence: strength rules apply when a password is set, never at login,
 * so tightening the rules later cannot lock existing users out.
 *
 * @param identifier a username (case-insensitive) or, when it contains {@code @}, an email (exact match)
 */
public record LoginRequest(
        @NotBlank @Size(max = EMAIL_MAX_LENGTH) String identifier,
        @NotBlank String password) {

    /** Leaves the password out so that logging a request can never leak it. */
    @Override
    public String toString() {
        return "LoginRequest[identifier=" + identifier + "]";
    }
}
