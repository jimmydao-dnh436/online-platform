package com.project.online_platform.user.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.user.dto.RefreshTokenRequest;
import com.project.online_platform.user.model.RevocationReason;
import com.project.online_platform.user.repository.UserRepository;

/**
 * Use case: end one session by revoking its refresh token.
 * The access token cannot be revoked (it is stateless) and stays valid until it expires, at most 15 minutes.
 */
@Service
public class LogoutService {

    private final RefreshTokenService refreshTokens;

    private final UserRepository users;

    public LogoutService(RefreshTokenService refreshTokens, UserRepository users) {
        this.refreshTokens = refreshTokens;
        this.users = users;
    }

    /**
     * Idempotent: an unknown, expired or already revoked token is not an error, so the response never reveals
     * whether a token existed. Other sessions of the same user are not touched.
     * <p>
     * The account lock orders a logout against a refresh of the same token: without it that refresh could read the
     * token as active, lose it to this logout and report the loss as reuse.
     */
    @Transactional
    public void logout(RefreshTokenRequest request) {
        refreshTokens.findOwner(request.refreshToken()).ifPresent(userId -> {
            users.lockById(userId);
            refreshTokens.revokeByRawToken(request.refreshToken(), RevocationReason.LOGOUT);
        });
    }
}
