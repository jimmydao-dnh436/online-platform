package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.project.online_platform.shared.security.jwt.JwtUtils;
import com.project.online_platform.user.dto.AuthResponse;
import com.project.online_platform.user.model.PlatformRole;

@ExtendWith(MockitoExtension.class)
class TokenIssuerTest {

    @Mock
    private JwtUtils jwtUtils;
    @Mock
    private RefreshTokenService refreshTokenService;

    @Test
    void putsTheRoleAndTheSessionVersionOfTheAccountIntoTheAccessTokenAndIssuesARefreshToken() {
        UUID userId = UUID.randomUUID();
        when(jwtUtils.generateAccessToken(userId, "admin@example.com", List.of("ADMIN"), 4)).thenReturn("access-jwt");
        when(refreshTokenService.issue(userId)).thenReturn("refresh-token");
        when(jwtUtils.accessTokenTtlSeconds()).thenReturn(900L);

        AuthResponse pair = new TokenIssuer(jwtUtils, refreshTokenService)
                .issueFor(userId, "admin@example.com", PlatformRole.ADMIN, 4);

        assertThat(pair.accessToken()).isEqualTo("access-jwt");
        assertThat(pair.refreshToken()).isEqualTo("refresh-token");
        assertThat(pair.tokenType()).isEqualTo("Bearer");
        assertThat(pair.expiresIn()).isEqualTo(900);
        verify(refreshTokenService).issue(userId);
    }
}
