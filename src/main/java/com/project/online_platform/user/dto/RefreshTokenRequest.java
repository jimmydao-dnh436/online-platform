package com.project.online_platform.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/auth/refresh} and {@code POST /api/v1/auth/logout}.
 * Both endpoints identify the session by its refresh token.
 *
 * @param refreshToken the raw token returned by register, login or a previous refresh. A real token is 43
 *                     characters; the cap only stops absurdly long input from being hashed.
 */
public record RefreshTokenRequest(@NotBlank @Size(max = 512) String refreshToken) {

    /** Leaves the token out so that logging a request can never leak a credential. */
    @Override
    public String toString() {
        return "RefreshTokenRequest[]";
    }
}
