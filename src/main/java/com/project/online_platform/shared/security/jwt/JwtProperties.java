package com.project.online_platform.shared.security.jwt;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Settings bound from the {@code app.jwt} block of {@code application.yaml}.
 *
 * @param secret          Base64-encoded HS256 key, injected from the {@code JWT_SECRET} environment variable
 * @param issuer          value of the {@code iss} claim, also required when verifying tokens
 * @param accessTokenTtl  lifetime of an access token
 * @param refreshTokenTtl lifetime of a refresh token
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(
        String secret,
        String issuer,
        Duration accessTokenTtl,
        Duration refreshTokenTtl) {

    /** Leaves the secret out so that logging the settings can never leak the signing key. */
    @Override
    public String toString() {
        return "JwtProperties[issuer=" + issuer + ", accessTokenTtl=" + accessTokenTtl
                + ", refreshTokenTtl=" + refreshTokenTtl + "]";
    }
}