package com.project.online_platform.user.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.user.dto.AuthResponse;
import com.project.online_platform.user.dto.RefreshTokenRequest;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.RefreshTokenEntity;
import com.project.online_platform.user.model.RevocationReason;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.UserRepository;

/**
 * Use case: exchange a refresh token for a new token pair (rotation).
 * <ul>
 * <li>every successful call revokes the presented token and issues a new one;</li>
 * <li>presenting a token that was already rotated is treated as theft ("reuse"): all refresh tokens of that
 * user are revoked, so the user must log in again on every device;</li>
 * <li>a token revoked for another reason (logout, password change or reset, lock) is only refused.</li>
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
        UUID userId = refreshTokens.findOwner(request.refreshToken())
                // ERROR 401 INVALID_REFRESH_TOKEN: no token with this hash.
                .orElseThrow(AuthErrors::invalidRefreshToken);
        // The account row is locked before the token and the account are read: a concurrent password change, lock,
        // logout or rotation has then either committed and is visible below, or waits until this call commits.
        // Empty for a soft-deleted account.
        Optional<UUID> liveAccount = users.lockById(userId);
        RefreshTokenEntity token = refreshTokens.findByRawToken(request.refreshToken())
                // ERROR 401 INVALID_REFRESH_TOKEN: removed by the clean-up in the meantime.
                .orElseThrow(AuthErrors::invalidRefreshToken);

        if (token.getRevokedAt() != null) {
            // ERROR 401 INVALID_REFRESH_TOKEN. A rotated token that comes back means it leaked (rows revoked before
            // the reason was recorded count as rotated). After a logout, password change or lock it is only stale.
            if (token.getRevokedReason() == null || token.getRevokedReason() == RevocationReason.ROTATED) {
                revokeEverySession(userId);
            }
            throw AuthErrors.invalidRefreshToken();
        }
        if (!token.getExpiresAt().isAfter(Instant.now(clock))) {
            // ERROR 401 INVALID_REFRESH_TOKEN: expired.
            throw AuthErrors.invalidRefreshToken();
        }

        // findById skips soft-deleted accounts (@SQLRestriction on the entity), so a deleted user cannot refresh.
        UserEntity user = liveAccount.flatMap(users::findById)
                // ERROR 401 INVALID_REFRESH_TOKEN: the account was deleted.
                .orElseThrow(AuthErrors::invalidRefreshToken);
        if (user.getStatus() == AccountStatus.LOCKED) {
            // ERROR 403 ACCOUNT_LOCKED; the token is not consumed. A lock by an administrator also revokes every
            // token (FR-ACC-12), so those are refused above instead, and stay revoked after an unlock.
            throw AuthErrors.accountLocked();
        }

        // Conditional UPDATE: a second guard behind the account lock, so one token can never be rotated twice.
        if (!refreshTokens.revokeIfActive(token.getId(), RevocationReason.ROTATED)) {
            revokeEverySession(userId);
            throw AuthErrors.invalidRefreshToken();
        }
        return tokenIssuer.issueFor(user.getId(), user.getEmail(), user.getPlatformRole(),
                user.getAuthVersion());
    }

    private void revokeEverySession(UUID userId) {
        refreshTokens.revokeAllOfUser(userId, RevocationReason.REUSE_DETECTED);
        SecurityEvents.record(SecurityEvents.Type.REFRESH_TOKEN_REUSE, userId);
    }
}
