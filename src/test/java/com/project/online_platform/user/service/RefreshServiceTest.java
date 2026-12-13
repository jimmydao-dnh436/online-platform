package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.pkg.exception.ApiException;
import com.project.online_platform.user.dto.AuthResponse;
import com.project.online_platform.user.dto.RefreshTokenRequest;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.RefreshTokenEntity;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class RefreshServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-23T00:00:00Z");
    private static final String RAW = "raw-refresh-token";

    @Mock
    private RefreshTokenService refreshTokens;
    @Mock
    private UserRepository users;
    @Mock
    private TokenIssuer tokenIssuer;

    private RefreshService service;
    private UserEntity user;
    private RefreshTokenEntity token;

    @BeforeEach
    void setUp() {
        service = new RefreshService(refreshTokens, users, tokenIssuer, Clock.fixed(NOW, ZoneOffset.UTC));

        user = new UserEntity();
        user.setId(UUID.randomUUID());
        user.setEmail("learner@example.com");
        user.setAuthVersion(6);

        token = new RefreshTokenEntity();
        token.setId(UUID.randomUUID());
        token.setUserId(user.getId());
        token.setExpiresAt(NOW.plusSeconds(3600));
    }

    @Test
    void rotatesTheTokenAndIssuesANewPair() {
        AuthResponse pair = AuthResponse.bearer("new-access", "new-refresh", 900);
        when(refreshTokens.findByRawToken(RAW)).thenReturn(Optional.of(token));
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        when(refreshTokens.revokeIfActive(token.getId())).thenReturn(true);
        when(tokenIssuer.issueFor(user.getId(), user.getEmail(), user.getPlatformRole(), 6)).thenReturn(pair);

        AuthResponse result = service.refresh(new RefreshTokenRequest(RAW));

        assertThat(result).isSameAs(pair);
        verify(refreshTokens).revokeIfActive(token.getId());
    }

    @Test
    void unknownTokenIsInvalid() {
        when(refreshTokens.findByRawToken(RAW)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.refresh(new RefreshTokenRequest(RAW)))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(e.getCode()).isEqualTo("INVALID_REFRESH_TOKEN");
                });
        verifyNoInteractions(users, tokenIssuer);
    }

    @Test
    void aRevokedTokenIsReuseAndRevokesEveryTokenOfTheUser() {
        token.setRevokedAt(NOW.minusSeconds(60));
        when(refreshTokens.findByRawToken(RAW)).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> service.refresh(new RefreshTokenRequest(RAW)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("INVALID_REFRESH_TOKEN"));

        verify(refreshTokens).revokeAllOfUser(user.getId());
        verifyNoInteractions(tokenIssuer);
    }

    @Test
    void anExpiredTokenIsInvalidAndRevokesNothing() {
        token.setExpiresAt(NOW);
        when(refreshTokens.findByRawToken(RAW)).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> service.refresh(new RefreshTokenRequest(RAW)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("INVALID_REFRESH_TOKEN"));

        verify(refreshTokens, never()).revokeAllOfUser(user.getId());
        verify(refreshTokens, never()).revokeIfActive(token.getId());
    }

    @Test
    void aDeletedAccountCannotRefresh() {
        when(refreshTokens.findByRawToken(RAW)).thenReturn(Optional.of(token));
        when(users.findById(user.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.refresh(new RefreshTokenRequest(RAW)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("INVALID_REFRESH_TOKEN"));
        verifyNoInteractions(tokenIssuer);
    }

    @Test
    void aLockedAccountIsForbiddenAndTheTokenIsNotConsumed() {
        user.setStatus(AccountStatus.LOCKED);
        when(refreshTokens.findByRawToken(RAW)).thenReturn(Optional.of(token));
        when(users.findById(user.getId())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.refresh(new RefreshTokenRequest(RAW)))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo("ACCOUNT_LOCKED");
                });

        verify(refreshTokens, never()).revokeIfActive(token.getId());
        verifyNoInteractions(tokenIssuer);
    }

    @Test
    void losingTheRaceIsTreatedAsReuse() {
        when(refreshTokens.findByRawToken(RAW)).thenReturn(Optional.of(token));
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        // Another request revoked the token between our read and our conditional update.
        when(refreshTokens.revokeIfActive(token.getId())).thenReturn(false);

        assertThatThrownBy(() -> service.refresh(new RefreshTokenRequest(RAW)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("INVALID_REFRESH_TOKEN"));

        verify(refreshTokens).revokeAllOfUser(user.getId());
        verifyNoInteractions(tokenIssuer);
    }

    /**
     * Guards an invariant that a mock cannot show: the revoke-all of the reuse case only survives if the
     * transaction commits although the method throws. If someone removes noRollbackFor, this fails.
     */
    @Test
    void theTransactionCommitsWhenAnApiExceptionIsThrown() throws NoSuchMethodException {
        Method refresh = RefreshService.class.getMethod("refresh", RefreshTokenRequest.class);

        Transactional transactional = refresh.getAnnotation(Transactional.class);

        assertThat(transactional).isNotNull();
        assertThat(transactional.noRollbackFor()).contains(ApiException.class);
    }
}
