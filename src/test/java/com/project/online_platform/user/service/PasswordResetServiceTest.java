package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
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
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.mockito.Mockito.mock;
import com.project.online_platform.user.model.RevocationReason;
import com.project.online_platform.shared.error.ApiException;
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
    void requestResetInvalidatesOldTokensSavesHashedTokenAndSendsRawTokenViaEmail() {
        accountFoundByEmail();

        service.requestReset(new ForgotPasswordRequest("  learner@example.com  "));

        InOrder tokenOrder = inOrder(resetTokens);
        tokenOrder.verify(resetTokens).invalidateActiveOfUser(user.getId(), NOW);
        ArgumentCaptor<PasswordResetTokenEntity> savedCaptor = ArgumentCaptor.forClass(PasswordResetTokenEntity.class);
        tokenOrder.verify(resetTokens).save(savedCaptor.capture());
        PasswordResetTokenEntity saved = savedCaptor.getValue();

        ArgumentCaptor<String> rawTokenCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailSender).sendWithRetry(eq("learner@example.com"), rawTokenCaptor.capture());
        String rawToken = rawTokenCaptor.getValue();

        assertThat(rawToken).hasSize(43);
        assertThat(saved.getUserId()).isEqualTo(user.getId());
        assertThat(saved.getTokenHash()).isEqualTo(RefreshTokenService.hash(rawToken)).isNotEqualTo(rawToken);
        assertThat(saved.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(30)));
        assertThat(saved.getUsedAt()).isNull();
    }

    @Test
    void requestResetDispatchesEmailOnlyAfterTransactionCommitsAndSwallowsMailFailure() {
        accountFoundByEmail();
        org.mockito.Mockito.doThrow(new RuntimeException("SMTP down"))
                .when(emailSender).sendWithRetry(eq("learner@example.com"), any());

        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            service.requestReset(new ForgotPasswordRequest("learner@example.com"));

            // Not sent while the transaction is still open.
            verifyNoInteractions(emailSender);
            var synchronizations =
                    org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations();
            assertThat(synchronizations).hasSize(1);

            // Firing afterCommit sends the mail and swallows the failure so the HTTP endpoint still returns 202.
            synchronizations.get(0).afterCommit();
            verify(emailSender).sendWithRetry(eq("learner@example.com"), any());
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
        }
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
        accountFoundByEmail();

        service.requestReset(new ForgotPasswordRequest("learner@example.com"));

        verifyNoInteractions(resetTokens, emailSender);
    }

    @Test
    void resetPasswordConsumesTokenUpdatesHashAndRevokesAllRefreshTokens() {
        PasswordResetTokenEntity token = validToken();
        when(resetTokens.findByTokenHash(RefreshTokenService.hash("raw-reset-token"))).thenReturn(Optional.of(token));
        lockedAccount();
        when(resetTokens.markAsUsedIfActive(token.getId(), NOW)).thenReturn(1);
        when(passwordEncoder.encode("NewPass1!")).thenReturn("new-bcrypt-hash");
        when(users.bumpAuthVersion(user.getId())).thenReturn(1);

        service.resetPassword(new ResetPasswordRequest("raw-reset-token", "NewPass1!"));

        assertThat(user.getPasswordHash()).isEqualTo("new-bcrypt-hash");
        verify(users).save(user);
        verify(resetTokens).invalidateActiveOfUser(user.getId(), NOW);
        verify(refreshTokens).revokeAllOfUser(user.getId(), RevocationReason.PASSWORD_RESET);
        // The bump flushes pending changes, so it must come after the hash is set and saved.
        InOrder order = inOrder(users, refreshTokens);
        order.verify(users).save(user);
        order.verify(refreshTokens).revokeAllOfUser(user.getId(), RevocationReason.PASSWORD_RESET);
        order.verify(users).bumpAuthVersion(user.getId());
    }

    @Test
    void resetPasswordRejectsAPasswordOver72BytesBeforeTouchingTheToken() {
        // 73 bytes: the DTO regex would already refuse it, this is the service-level second line of defence.
        String tooLong = "A1!" + "x".repeat(70);

        assertError(new ResetPasswordRequest("raw-reset-token", tooLong), HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");

        verifyNoInteractions(resetTokens, users, passwordEncoder, refreshTokens);
    }

    @Test
    void resetPasswordCountsBytesNotCharacters() {
        // 38 characters but 73 bytes in UTF-8 (the e-acute below is 2 bytes): must be refused as well.
        String multiByte = "A1!" + "\u00e9".repeat(35);

        assertError(new ResetPasswordRequest("raw-reset-token", multiByte), HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
        verifyNoInteractions(resetTokens, users);
    }

    @Test
    void resetPasswordAcceptsExactly72Bytes() {
        String limit = "A1!" + "x".repeat(69);
        PasswordResetTokenEntity token = validToken();
        when(resetTokens.findByTokenHash(any())).thenReturn(Optional.of(token));
        lockedAccount();
        when(resetTokens.markAsUsedIfActive(token.getId(), NOW)).thenReturn(1);
        when(passwordEncoder.encode(limit)).thenReturn("hash");
        when(users.bumpAuthVersion(user.getId())).thenReturn(1);

        service.resetPassword(new ResetPasswordRequest("raw-reset-token", limit));

        verify(users).bumpAuthVersion(user.getId());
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
        verify(users, never()).bumpAuthVersion(any());
    }

    @Test
    void resetPasswordRejectsExpiredToken() {
        PasswordResetTokenEntity token = validToken();
        token.setExpiresAt(NOW);
        when(resetTokens.findByTokenHash(any())).thenReturn(Optional.of(token));

        assertError(new ResetPasswordRequest("expired-token", "NewPass1!"), HttpStatus.BAD_REQUEST, "INVALID_RESET_TOKEN");
        verify(users, never()).save(any());
        verify(users, never()).bumpAuthVersion(any());
    }

    @Test
    void resetPasswordRejectsLockedAccount() {
        PasswordResetTokenEntity token = validToken();
        user.setStatus(AccountStatus.LOCKED);
        when(resetTokens.findByTokenHash(any())).thenReturn(Optional.of(token));
        lockedAccount();

        assertError(new ResetPasswordRequest("raw-token", "NewPass1!"), HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED");
        verify(resetTokens, never()).markAsUsedIfActive(any(), any());
    }

    @Test
    void resetPasswordRejectsWhenConcurrentRequestAlreadyConsumedToken() {
        PasswordResetTokenEntity token = validToken();
        when(resetTokens.findByTokenHash(any())).thenReturn(Optional.of(token));
        lockedAccount();
        when(resetTokens.markAsUsedIfActive(token.getId(), NOW)).thenReturn(0);

        assertError(new ResetPasswordRequest("race-token", "NewPass1!"), HttpStatus.BAD_REQUEST, "INVALID_RESET_TOKEN");
        verify(users, never()).save(any());
        verify(users, never()).bumpAuthVersion(any());
        verifyNoInteractions(refreshTokens);
    }

    private void lockedAccount() {
        when(users.lockById(user.getId())).thenReturn(Optional.of(user.getId()));
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
    }

    /** Found by address, then read again under the row lock. */
    private void accountFoundByEmail() {
        UserRepository.SessionRow row = mock(UserRepository.SessionRow.class);
        when(row.getStatus()).thenReturn(user.getStatus());
        when(users.findByEmail("learner@example.com")).thenReturn(Optional.of(user));
        when(users.lockById(user.getId())).thenReturn(Optional.of(user.getId()));
        when(users.findSessionRowById(user.getId())).thenReturn(Optional.of(row));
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