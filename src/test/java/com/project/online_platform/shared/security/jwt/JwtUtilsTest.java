package com.project.online_platform.shared.security.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;

/**
 * Uses the real encoder and decoder built by {@link JwtConfig}, so a test passes only if a token we sign is
 * accepted by the same verification code that guards the endpoints.
 */
class JwtUtilsTest {

    /** 32 bytes of Base64: the minimum JwtConfig accepts. A fixed test key, never used outside tests. */
    private static final String SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static final String ISSUER = "online-platform";
    private static final Duration ACCESS_TTL = Duration.ofMinutes(15);

    private final JwtConfig config = new JwtConfig();
    private JwtProperties props;
    private JwtEncoder encoder;
    private JwtDecoder decoder;

    @BeforeEach
    void setUp() {
        props = new JwtProperties(SECRET, ISSUER, ACCESS_TTL, Duration.ofDays(7));
        SecretKey key = config.jwtSecretKey(props);
        encoder = config.jwtEncoder(key);
        decoder = config.jwtDecoder(key, props);
    }

    private JwtUtils utilsAt(Instant now) {
        return new JwtUtils(encoder, props, Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    void tokenCarriesSubjectEmailRolesAndIssuer() {
        UUID userId = UUID.randomUUID();
        String token = new JwtUtils(encoder, props, Clock.systemUTC())
                .generateAccessToken(userId, "learner@example.com", List.of("ADMIN"), 0);

        Jwt jwt = decoder.decode(token);

        assertThat(jwt.getSubject()).isEqualTo(userId.toString());
        // getIssuer() would parse the claim as a URL, and our issuer is a plain name
        assertThat(jwt.getClaimAsString("iss")).isEqualTo(ISSUER);
        assertThat(jwt.<String>getClaim("email")).isEqualTo("learner@example.com");
        assertThat(jwt.<List<String>>getClaim(JwtUtils.ROLES_CLAIM)).containsExactly("ADMIN");
    }

    @Test
    void tokenCarriesTheSessionVersionInTheVerClaim() {
        String token = utilsAt(Instant.now()).generateAccessToken(UUID.randomUUID(), "a@example.com", List.of("USER"), 7);

        Number ver = decoder.decode(token).getClaim(JwtUtils.VERSION_CLAIM);

        assertThat(JwtUtils.VERSION_CLAIM).isEqualTo("ver");
        assertThat(ver.intValue()).isEqualTo(7);
    }

    @Test
    void expiresExactlyOneAccessTokenLifetimeAfterIssue() {
        Instant now = Instant.now();
        String token = utilsAt(now).generateAccessToken(UUID.randomUUID(), "learner@example.com", List.of("USER"), 0);

        Jwt jwt = decoder.decode(token);

        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(ACCESS_TTL);
    }

    @Test
    void everyTokenGetsItsOwnId() {
        JwtUtils utils = new JwtUtils(encoder, props, Clock.systemUTC());
        UUID userId = UUID.randomUUID();

        String first = decoder.decode(utils.generateAccessToken(userId, "a@example.com", List.of("USER"), 0)).getId();
        String second = decoder.decode(utils.generateAccessToken(userId, "a@example.com", List.of("USER"), 0)).getId();

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void reportsTheLifetimeInSeconds() {
        assertThat(utilsAt(Instant.now()).accessTokenTtlSeconds()).isEqualTo(900);
    }

    @Test
    void decoderRejectsAnExpiredToken() {
        Instant longAgo = Instant.now().minus(Duration.ofDays(1));
        String token = utilsAt(longAgo).generateAccessToken(UUID.randomUUID(), "a@example.com", List.of("USER"), 0);

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void decoderRejectsATokenFromAnotherIssuer() {
        JwtProperties otherIssuer = new JwtProperties(SECRET, "someone-else", ACCESS_TTL, Duration.ofDays(7));
        String token = new JwtUtils(encoder, otherIssuer, Clock.systemUTC())
                .generateAccessToken(UUID.randomUUID(), "a@example.com", List.of("USER"), 0);

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void startupFailsWhenTheSecretIsMissing() {
        JwtProperties noSecret = new JwtProperties(" ", ISSUER, ACCESS_TTL, Duration.ofDays(7));

        assertThatThrownBy(() -> config.jwtSecretKey(noSecret))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("JWT_SECRET");
    }

    @Test
    void startupFailsWhenTheSecretIsShorterThan32Bytes() {
        // 16 bytes of Base64: too short for HS256.
        JwtProperties shortSecret = new JwtProperties("MDEyMzQ1Njc4OWFiY2RlZg==", ISSUER, ACCESS_TTL,
                Duration.ofDays(7));

        assertThatThrownBy(() -> config.jwtSecretKey(shortSecret))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("32 bytes");
    }
}
