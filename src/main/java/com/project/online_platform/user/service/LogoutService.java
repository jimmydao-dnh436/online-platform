package com.project.online_platform.user.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.user.dto.RefreshTokenRequest;

/**
 * Use case: end one session by revoking its refresh token.
 * The access token cannot be revoked (it is stateless) and stays valid until it expires, at most 15 minutes.
 */
@Service
public class LogoutService {

    private final RefreshTokenService refreshTokens;

    public LogoutService(RefreshTokenService refreshTokens) {
        this.refreshTokens = refreshTokens;
    }

    /**
     * Idempotent: an unknown, expired or already revoked token is not an error, so the response never reveals
     * whether a token existed. Other sessions of the same user are not touched.
     */
    @Transactional
    public void logout(RefreshTokenRequest request) {
        refreshTokens.revokeByRawToken(request.refreshToken());
    }
}
