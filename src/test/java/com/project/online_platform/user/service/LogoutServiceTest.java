package com.project.online_platform.user.service;

import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.project.online_platform.user.dto.RefreshTokenRequest;

@ExtendWith(MockitoExtension.class)
class LogoutServiceTest {

    @Mock
    private RefreshTokenService refreshTokens;
    @InjectMocks
    private LogoutService service;

    @Test
    void revokesTheTokenByItsRawValue() {
        service.logout(new RefreshTokenRequest("raw-refresh-token"));

        verify(refreshTokens).revokeByRawToken("raw-refresh-token");
    }

    @Test
    void anUnknownTokenIsNotAnErrorBecauseTheCallIsIdempotent() {
        // revokeByRawToken returns nothing and ignores the row count: reaching the end without an exception
        // is the behaviour under test (the endpoint answers 204 for unknown and revoked tokens alike).
        service.logout(new RefreshTokenRequest("never-issued"));

        verify(refreshTokens).revokeByRawToken("never-issued");
    }
}
