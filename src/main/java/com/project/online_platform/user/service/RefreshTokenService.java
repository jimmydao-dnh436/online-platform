package com.project.online_platform.user.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.project.online_platform.pkg.jwtutils.JwtProperties;
import com.project.online_platform.user.model.RefreshTokenEntity;
import com.project.online_platform.user.repository.RefreshTokenRepository;

/** Creates refresh tokens and stores their hashes. Used only inside the user module. */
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
