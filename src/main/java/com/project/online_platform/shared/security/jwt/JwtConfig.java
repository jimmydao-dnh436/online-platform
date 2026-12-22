package com.project.online_platform.shared.security.jwt;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;

/**
 * Wires the shared HS256 key into the JWT encoder and decoder beans.
 * This is the only class that handles the signing secret.
 */

@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class JwtConfig {

    /** HS256 requires a key of at least 256 bits. */
    private static final int MIN_KEY_BYTES = 32;
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    /**
     * Decodes the Base64 secret. Fails fast at startup when it is missing or too short,
     * so a misconfigured deployment never issues weakly signed tokens.
     */
    @Bean
    SecretKey jwtSecretKey(JwtProperties props) {
        if (props.secret() == null || props.secret().isBlank()) {
            throw new IllegalStateException("Missing app.jwt.secret (environment variable JWT_SECRET)");
        }
        byte[] keyBytes = Base64.getDecoder().decode(props.secret());
        if (keyBytes.length < MIN_KEY_BYTES) {
            throw new IllegalStateException("app.jwt.secret must be at least " + MIN_KEY_BYTES + " bytes");
        }
        return new SecretKeySpec(keyBytes, HMAC_ALGORITHM);
    }

        /** Signs the access tokens issued by {@link JwtUtils}. */
    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSecretKey));
    }

    /**
     * Verifies the signature, expiry and issuer of every incoming bearer token.
     * Accepting HS256 only prevents algorithm-substitution attacks.
     */
    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtSecretKey, JwtProperties props) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSecretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(props.issuer()));
        return decoder;
    }
}