package com.project.online_platform.pkg.jwtutils;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * Issues short-lived access tokens. Verification is done by the {@code JwtDecoder} bean.
 * Tokens carry no role: authorization decisions are read from the database on each request.
 */
@Component
public class JwtUtils {

    private static final String EMAIL_CLAIM = "email";

    private final JwtEncoder jwtEncoder;
    private final JwtProperties props;
    // Injected rather than calling Instant.now() so that tests can pin the time.
    private final Clock clock;

    public JwtUtils(JwtEncoder jwtEncoder, JwtProperties props, Clock clock) {
        this.jwtEncoder = jwtEncoder;
        this.props = props;
        this.clock = clock;
    }

    /**
     * Builds and signs an access token.
     *
     * @param userId the user id, stored as the {@code sub} claim
     * @param email  the user's email, for display purposes only
     * @return the compact serialized JWT
     */
    public String generateAccessToken(UUID userId, String email) {
        Instant now = Instant.now(clock);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(props.issuer())
                .subject(userId.toString())
                // Unique id per token, reserved for a future blacklist.
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plus(props.accessTokenTtl()))
                .claim(EMAIL_CLAIM, email)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    /** Lifetime of an access token in seconds, returned to clients as {@code expiresIn}. */
    public long accessTokenTtlSeconds() {
        return props.accessTokenTtl().toSeconds();
    }
}