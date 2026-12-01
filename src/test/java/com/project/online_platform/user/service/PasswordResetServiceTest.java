package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.project.online_platform.pkg.exception.ApiException;
import com.project.online_platform.user.dto.ForgotPasswordRequest;
import com.project.online_platform.user.dto.ResetPasswordRequest;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.PasswordResetTokenEntity;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.PasswordResetTokenRepository;
import com.project.online_platform.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-15T05:00:00Z");

    @Mock
    private UserRepository users;
    @Mock
    private PasswordResetTokenRepository resetTokens;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private RefreshTokenService refreshTokens;
    @Mock
    private PasswordResetEmailSender emailSender;

    private PasswordResetService service;
    private UserEntity user;

    @BeforeEach
    void setUp() {
        service = new PasswordResetService(users, resetTokens, passwordEncoder, refreshTokens, emailSender,
                Clock.fixed(NOW, ZoneOffset.UTC));

        user = new UserEntity();
        user.setId(UUID.randomUUID());
        user.setEmail("learner@example.com");
        user.setStatus(AccountStatus.ACTIVE);
    }

    @Test
    void requestResetSavesHashedTokenAndSendsRawTokenViaEmail() {
        when(users.findByEmail("learner@example.com")).thenReturn(Optional.of(user));

        service.requestReset(new ForgotPasswordRequest("learner@example.com"));

        ArgumentCaptor<String> rawTokenCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailSender).sendWithRetry(eq("learner@example.com"), rawTokenCaptor.capture());
        String rawToken = rawTokenCaptor.getValue();

        ArgumentCaptor<PasswordResetTokenEntity> savedCaptor = ArgumentCaptor.forClass(PasswordResetTokenEntity.class);
        verify(resetTokens).save(savedCaptor.capture());
        PasswordResetTokenEntity saved = savedCaptor.getValue();

        assertThat(rawToken).hasSize(43);
        assertThat(saved.getUserId()).isEqualTo(user.getId());
        assertThat(saved.getTokenHash()).isEqualTo(RefreshTokenService.hash(rawToken)).isNotEqualTo(rawToken);
        assertThat(saved.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(30)));
        assertThat(saved.getUsedAt()).isNull();
    }

    @Test
    void requestResetSilentlyReturnsWhenEmailDoesNotExist() {
        when(users.findByEmail("ghost@example.com")).thenReturn(Optional.empty());

        service.requestReset(new ForgotPasswordRequest("ghost@example.com"));

        verifyNoInteractions(resetTokens, emailSender);
    }

    @Test
    void requestResetSilentlyReturnsWhenAccountIsLocked() {
        user.setStatus(AccountStatus.LOCKED);
        when(users.findByEmail("learner@example.com")).thenReturn(Optional.of(user));

        service.requestReset(new ForgotPasswordRequest("learner@example.com"));

        verifyNoInteractions(resetTokens, emailSender);
    }

    @Test
    void resetPasswordConsumesTokenUpdatesHashAndRevokesAllRefreshTokens() {
        PasswordResetTokenEntity token = validToken();
        when(resetTokens.findByTokenHash(RefreshTokenService.hash("raw-reset-token"))).thenReturn(Optional.of(token));
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        when(resetTokens.markAsUsedIfActive(token.getId(), NOW)).thenReturn(1);
        when(passwordEncoder.encode("NewPass1!")).thenReturn("new-bcrypt-hash");

        service.resetPassword(new ResetPasswordRequest("raw-reset-token", "NewPass1!"));

        assertThat(user.getPasswordHash()).isEqualTo("new-bcrypt-hash");
        verify(users).save(user);
        verify(refreshTokens).revokeAllOfUser(user.getId());
    }

    @Test
    void resetPasswordRejectsUnknownToken() {
        when(resetTokens.findByTokenHash(any())).thenReturn(Optional.empty());

        assertError(new ResetPasswordRequest("unknown", "NewPass1!"), HttpStatus.BAD_REQUEST, "INVALID_RESET_TOKEN");
        verifyNoInteractions(users, passwordEncoder, refreshTokens);
    }

    @Test
    void resetPasswordRejectsAlreadyUsedToken() {
        PasswordResetTokenEntity token = validToken();
        token.setUsedAt(NOW.minusSeconds(10));
        when(resetTokens.findByTokenHash(any())).thenReturn(Optional.of(token));

        assertError(new ResetPasswordRequest("used-token", "NewPass1!"), HttpStatus.BAD_REQUEST, "INVALID_RESET_TOKEN");
        verify(users, never()).save(any());
    }

    @Test
    void resetPasswordRejectsExpiredToken() {
        PasswordResetTokenEntity token = validToken();
        token.setExpiresAt(NOW);
        when(resetTokens.findByTokenHash(any())).thenReturn(Optional.of(token));

        assertError(new ResetPasswordRequest("expired-token", "NewPass1!"), HttpStatus.BAD_REQUEST, "INVALID_RESET_TOKEN");
        verify(users, never()).save(any());
    }

    @Test
    void resetPasswordRejectsLockedAccount() {
        PasswordResetTokenEntity token = validToken();
        user.setStatus(AccountStatus.LOCKED);
        when(resetTokens.findByTokenHash(any())).thenReturn(Optional.of(token));
        when(users.findById(user.getId())).thenReturn(Optional.of(user));

        assertError(new ResetPasswordRequest("raw-token", "NewPass1!"), HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED");
        verify(resetTokens, never()).markAsUsedIfActive(any(), any());
    }

    @Test
    void resetPasswordRejectsWhenConcurrentRequestAlreadyConsumedToken() {
        PasswordResetTokenEntity token = validToken();
        when(resetTokens.findByTokenHash(any())).thenReturn(Optional.of(token));
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        when(resetTokens.markAsUsedIfActive(token.getId(), NOW)).thenReturn(0);

        assertError(new ResetPasswordRequest("race-token", "NewPass1!"), HttpStatus.BAD_REQUEST, "INVALID_RESET_TOKEN");
        verify(users, never()).save(any());
        verifyNoInteractions(refreshTokens);
    }

    private PasswordResetTokenEntity validToken() {
        PasswordResetTokenEntity token = new PasswordResetTokenEntity();
        token.setId(UUID.randomUUID());
        token.setUserId(user.getId());
        token.setExpiresAt(NOW.plusSeconds(600));
        return token;
    }

    private void assertError(ResetPasswordRequest request, HttpStatus expectedStatus, String expectedCode) {
        assertThatThrownBy(() -> service.resetPassword(request))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(expectedStatus);
                    assertThat(e.getCode()).isEqualTo(expectedCode);
                });
    }
}