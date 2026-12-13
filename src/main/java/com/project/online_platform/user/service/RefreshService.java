package com.project.online_platform.user.service;

import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.pkg.exception.ApiException;
import com.project.online_platform.user.dto.AuthResponse;
import com.project.online_platform.user.dto.RefreshTokenRequest;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.RefreshTokenEntity;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.UserRepository;

/**
 * Use case: exchange a refresh token for a new token pair (rotation).
 * <ul>
 * <li>every successful call revokes the presented token and issues a new one;</li>
 * <li>presenting a token that was already revoked is treated as theft ("reuse"): all refresh tokens of that
 * user are revoked, so the user must log in again on every device.</li>
 * </ul>
 */
@Service
public class RefreshService {

    private final RefreshTokenService refreshTokens;
    private final UserRepository users;
    private final TokenIssuer tokenIssuer;
    private final Clock clock;

    public RefreshService(RefreshTokenService refreshTokens, UserRepository users, TokenIssuer tokenIssuer,
            Clock clock) {
        this.refreshTokens = refreshTokens;
        this.users = users;
        this.tokenIssuer = tokenIssuer;
        this.clock = clock;
    }

    /**
     * {@code noRollbackFor = ApiException.class} is required, not a convenience. In the reuse case this method
     * first revokes all tokens of the user and then throws {@code 401}. Without it, the exception would roll
     * the transaction back and the revocation would be undone, leaving the stolen token family usable.
     * No other path writes anything before it throws, so keeping the commit is harmless there.
     *
     * @throws ApiException {@code 401 INVALID_REFRESH_TOKEN} for an unknown, expired or reused token or a
     *         deleted account; {@code 403 ACCOUNT_LOCKED} when the account is locked
     */
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse refresh(RefreshTokenRequest request) {
        RefreshTokenEntity token = refreshTokens.findByRawToken(request.refreshToken())
                // ERROR 401 INVALID_REFRESH_TOKEN: no token with this hash.
                .orElseThrow(AuthErrors::invalidRefreshToken);

        if (token.getRevokedAt() != null) {
            // ERROR 401 INVALID_REFRESH_TOKEN (reuse): a revoked token came back, so assume it leaked.
            refreshTokens.revokeAllOfUser(token.getUserId());
            throw AuthErrors.invalidRefreshToken();
        }
        if (!token.getExpiresAt().isAfter(Instant.now(clock))) {
            // ERROR 401 INVALID_REFRESH_TOKEN: expired.
            throw AuthErrors.invalidRefreshToken();
        }

        // findById skips soft-deleted accounts (@SQLRestriction on the entity), so a deleted user cannot refresh.
        UserEntity user = users.findById(token.getUserId())
                // ERROR 401 INVALID_REFRESH_TOKEN: the account was deleted.
                .orElseThrow(AuthErrors::invalidRefreshToken);
        if (user.getStatus() == AccountStatus.LOCKED) {
            // ERROR 403 ACCOUNT_LOCKED; the token is not consumed. A lock by an administrator also revokes every
            // token (FR-ACC-12), so those fail above as reuse instead, and stay revoked after an unlock.
            throw AuthErrors.accountLocked();
        }

        // Conditional UPDATE instead of read-then-write: of two simultaneous refreshes with the same token,
        // exactly one gets "1 row changed"; the other lost the race and is treated as reuse.
        if (!refreshTokens.revokeIfActive(token.getId())) {
            refreshTokens.revokeAllOfUser(token.getUserId());
            throw AuthErrors.invalidRefreshToken();
        }
        return tokenIssuer.issueFor(user.getId(), user.getEmail(), user.getPlatformRole(),
                user.getAuthVersion());
    }
}
