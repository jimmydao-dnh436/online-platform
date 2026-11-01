package com.project.online_platform.user.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.project.online_platform.pkg.jwtutils.JwtUtils;
import com.project.online_platform.user.dto.AuthResponse;
import com.project.online_platform.user.model.PlatformRole;

/**
 * Builds the token pair returned after a successful login or refresh.
 * Shared so that both use cases hand out tokens in exactly the same way.
 */
@Component
class TokenIssuer {

    private final JwtUtils jwtUtils;
    private final RefreshTokenService refreshTokenService;

    TokenIssuer(JwtUtils jwtUtils, RefreshTokenService refreshTokenService) {
        this.jwtUtils = jwtUtils;
        this.refreshTokenService = refreshTokenService;
    }

    /**
     * Must run inside the caller's transaction: it inserts a refresh-token row for the given user.
     * The role is read from the account by the caller and copied into the access token's {@code roles} claim.
     */
    AuthResponse issueFor(UUID userId, String email, PlatformRole role) {
        String accessToken = jwtUtils.generateAccessToken(userId, email, List.of(role.name()));
        String refreshToken = refreshTokenService.issue(userId);
        return AuthResponse.bearer(accessToken, refreshToken, jwtUtils.accessTokenTtlSeconds());
    }
}
