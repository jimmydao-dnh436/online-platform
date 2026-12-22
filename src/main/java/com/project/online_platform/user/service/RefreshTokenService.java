package com.project.online_platform.user.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.project.online_platform.shared.security.jwt.JwtProperties;
import com.project.online_platform.user.model.RefreshTokenEntity;
import com.project.online_platform.user.model.RevocationReason;
import com.project.online_platform.user.repository.RefreshTokenRepository;

/**
 * Creates refresh tokens, stores their hashes, and looks them up or revokes them by their raw value.
 * Used only inside the user module; the rules (rotation, reuse detection) live in {@link RefreshService}.
 */
@Service
class RefreshTokenService {

    /** 32 bytes = 256 bits of randomness, which cannot be guessed or brute-forced. */
    private static final int TOKEN_BYTES = 32;

    // SecureRandom is thread-safe, so one shared instance is enough.
    private final SecureRandom secureRandom = new SecureRandom();
    private final RefreshTokenRepository refreshTokens;
    private final JwtProperties props;
    private final Clock clock;

    RefreshTokenService(RefreshTokenRepository refreshTokens, JwtProperties props, Clock clock) {
        this.refreshTokens = refreshTokens;
        this.props = props;
        this.clock = clock;
    }

    /**
     * Issues a new refresh token for the user and stores its hash.
     *
     * @return the raw token. This is the only moment it exists in plain text; it is returned to the client
     *         and never stored.
     */
    String issue(UUID userId) {
        byte[] randomBytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(randomBytes);
        // URL-safe Base64 without padding keeps the token safe to put in JSON, headers or a cookie.
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        RefreshTokenEntity entity = new RefreshTokenEntity();
        entity.setUserId(userId);
        entity.setTokenHash(hash(rawToken));
        entity.setExpiresAt(Instant.now(clock).plus(props.refreshTokenTtl()));
        refreshTokens.save(entity);
        return rawToken;
    }

    /** Finds the stored row of a raw token: the raw value is hashed first, the database only knows hashes. */
    Optional<RefreshTokenEntity> findByRawToken(String rawToken) {
        return refreshTokens.findByTokenHash(hash(rawToken));
    }

    /** The user a raw token was issued to. Loads no token row, see {@code UserRepository.lockById}. */
    Optional<UUID> findOwner(String rawToken) {
        return refreshTokens.findUserIdByTokenHash(hash(rawToken));
    }

    /**
     * Revokes one token if it is still active.
     *
     * @return {@code true} when this call revoked it, {@code false} when it was already revoked
     */
    boolean revokeIfActive(UUID tokenId, RevocationReason reason) {
        return refreshTokens.revokeIfActive(tokenId, Instant.now(clock), reason) == 1;
    }

    /** Revokes every active refresh token of the user, so the user must log in again on every device. */
    void revokeAllOfUser(UUID userId, RevocationReason reason) {
        refreshTokens.revokeAllActiveOfUser(userId, Instant.now(clock), reason);
    }

    /** Revokes the token with this raw value if it is active. Unknown or already revoked tokens are ignored. */
    void revokeByRawToken(String rawToken, RevocationReason reason) {
        refreshTokens.revokeActiveByHash(hash(rawToken), Instant.now(clock), reason);
    }

    /**
     * SHA-256 hex digest of a raw token. A fast hash is enough here, unlike for passwords: the token is
     * 256 random bits, so there is nothing to brute-force, and a deterministic hash lets /refresh find
     * the row by hash with one indexed lookup.
     */
    static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            // Every Java platform must provide SHA-256, so this cannot happen.
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
