package com.project.online_platform.shared.security.jwt;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Issues short-lived access tokens. Verification is done by the {@code JwtDecoder} bean.
 * Tokens carry the platform roles of the account in the {@code roles} claim. A role change therefore takes
 * effect when the user's next token is issued (at most one access-token lifetime later). The {@code ver} claim
 * ties a token to the account's session version, which lets password changes and locks revoke old tokens.
 */
@Component
public class JwtUtils {

    private static final String EMAIL_CLAIM = "email";
    /** Name of the claim that SecurityConfig maps to Spring authorities (ROLE_USER, ROLE_ADMIN). */
    public static final String ROLES_CLAIM = "roles";
    /**
     * Name of the claim that carries the account's session version ({@code users.auth_version}). A token is only
     * accepted while this value equals the stored one, so bumping the stored version revokes every older token.
     */
    public static final String VERSION_CLAIM = "ver";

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
     * @param roles  the platform roles of the account, as plain names such as {@code USER} or {@code ADMIN}
     *               (plain strings, so this shared package does not depend on the user module)
     * @param authVersion the account's current session version, stored as the {@code ver} claim
     * @return the compact serialized JWT
     */
    public String generateAccessToken(UUID userId, String email, List<String> roles, int authVersion) {
        Instant now = Instant.now(clock);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(props.issuer())
                .subject(userId.toString())
                // Unique id per token, reserved for a future blacklist.
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plus(props.accessTokenTtl()))
                .claim(EMAIL_CLAIM, email)
                .claim(ROLES_CLAIM, roles)
                .claim(VERSION_CLAIM, authVersion)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    /** Lifetime of an access token in seconds, returned to clients as {@code expiresIn}. */
    public long accessTokenTtlSeconds() {
        return props.accessTokenTtl().toSeconds();
    }
}