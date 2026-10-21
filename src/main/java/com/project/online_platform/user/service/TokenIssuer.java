package com.project.online_platform.user.service;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.project.online_platform.pkg.jwtutils.JwtUtils;
import com.project.online_platform.user.dto.AuthResponse;

/**
 * Builds the token pair returned after a successful register or login.
 * Shared so that both use cases (and /refresh later) hand out tokens in exactly the same way.
 */
@Component
class TokenIssuer {

    private final JwtUtils jwtUtils;
    private final RefreshTokenService refreshTokenService;

    TokenIssuer(JwtUtils jwtUtils, RefreshTokenService refreshTokenService) {
        this.jwtUtils = jwtUtils;
        this.refreshTokenService = refreshTokenService;
    }

    /** Must run inside the caller's transaction: it inserts a refresh-token row for the given user. */
    AuthResponse issueFor(UUID userId, String email) {
        String accessToken = jwtUtils.generateAccessToken(userId, email);
        String refreshToken = refreshTokenService.issue(userId);
        return AuthResponse.bearer(accessToken, refreshToken, jwtUtils.accessTokenTtlSeconds());
    }
}
