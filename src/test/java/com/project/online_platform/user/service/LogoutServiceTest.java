package com.project.online_platform.user.service;

import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;
import org.mockito.InOrder;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import com.project.online_platform.user.repository.UserRepository;
import com.project.online_platform.user.model.RevocationReason;
import com.project.online_platform.user.dto.RefreshTokenRequest;

@ExtendWith(MockitoExtension.class)
class LogoutServiceTest {

    @Mock
    private RefreshTokenService refreshTokens;
    @Mock
    private UserRepository users;
    @InjectMocks
    private LogoutService service;

    @Test
    void revokesTheTokenByItsRawValue() {
        UUID owner = UUID.randomUUID();
        when(refreshTokens.findOwner("raw-refresh-token")).thenReturn(Optional.of(owner));

        service.logout(new RefreshTokenRequest("raw-refresh-token"));

        InOrder order = inOrder(users, refreshTokens);
        order.verify(users).lockById(owner);
        order.verify(refreshTokens).revokeByRawToken("raw-refresh-token", RevocationReason.LOGOUT);
    }

    @Test
    void anUnknownTokenIsNotAnErrorBecauseTheCallIsIdempotent() {
        // Reaching the end without an exception is the behaviour under test (the endpoint answers 204 for unknown
        // and revoked tokens alike).
        service.logout(new RefreshTokenRequest("never-issued"));

        verifyNoInteractions(users);
    }
}
