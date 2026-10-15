package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.project.online_platform.pkg.jwtutils.JwtProperties;
import com.project.online_platform.user.model.RefreshTokenEntity;
import com.project.online_platform.user.repository.RefreshTokenRepository;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-15T00:00:00Z");

    @Mock
    private RefreshTokenRepository refreshTokens;

    @Test
    void storesOnlyTheHashOfTheReturnedToken() {
        JwtProperties props = new JwtProperties("unused", "online-platform", Duration.ofMinutes(15), Duration.ofDays(7));
        RefreshTokenService service = new RefreshTokenService(refreshTokens, props, Clock.fixed(NOW, ZoneOffset.UTC));
        UUID userId = UUID.randomUUID();

        String rawToken = service.issue(userId);

        ArgumentCaptor<RefreshTokenEntity> saved = ArgumentCaptor.forClass(RefreshTokenEntity.class);
        verify(refreshTokens).save(saved.capture());
        RefreshTokenEntity entity = saved.getValue();
        // 32 random bytes in unpadded Base64 are 43 characters.
        assertThat(rawToken).hasSize(43).matches("[A-Za-z0-9_-]+");
        assertThat(entity.getTokenHash()).isEqualTo(RefreshTokenService.hash(rawToken)).isNotEqualTo(rawToken);
        assertThat(entity.getUserId()).isEqualTo(userId);
        assertThat(entity.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(7)));
        assertThat(entity.getRevokedAt()).isNull();
    }

    @Test
    void hashIsSha256Hex() {
        // Standard SHA-256 test vector for the input "abc".
        assertThat(RefreshTokenService.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void everyTokenIsDifferent() {
        JwtProperties props = new JwtProperties("unused", "online-platform", Duration.ofMinutes(15), Duration.ofDays(7));
        RefreshTokenService service = new RefreshTokenService(refreshTokens, props, Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(service.issue(UUID.randomUUID())).isNotEqualTo(service.issue(UUID.randomUUID()));
    }
}
