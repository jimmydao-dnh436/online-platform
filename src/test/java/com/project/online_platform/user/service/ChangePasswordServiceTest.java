package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.RevocationReason;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.user.dto.ChangePasswordRequest;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.PasswordResetTokenRepository;
import com.project.online_platform.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class ChangePasswordServiceTest {

    @Mock
    private UserRepository users;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private RefreshTokenService refreshTokens;

    @Mock
    private PasswordResetTokenRepository resetTokens;

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");

    private ChangePasswordService service;

    private UUID userId;
    private UserEntity user;

    @BeforeEach
    void setUp() {
        service = new ChangePasswordService(users, passwordEncoder, refreshTokens, resetTokens,
                Clock.fixed(NOW, ZoneOffset.UTC));
        userId = UUID.randomUUID();
        user = new UserEntity();
        user.setId(userId);
        user.setPasswordHash("old-bcrypt-hash");
    }

    @Test
    void changesPasswordAndRevokesAllActiveRefreshTokens() {
        lockedAccount(user);
        when(users.bumpAuthVersion(userId)).thenReturn(1);
        when(passwordEncoder.matches("OldPass1!", "old-bcrypt-hash")).thenReturn(true);
        when(passwordEncoder.encode("NewPass2@")).thenReturn("new-bcrypt-hash");

        service.changePassword(userId, new ChangePasswordRequest("OldPass1!", "NewPass2@"));

        assertThat(user.getPasswordHash()).isEqualTo("new-bcrypt-hash");
        verify(users).save(user);
        verify(refreshTokens).revokeAllOfUser(userId, RevocationReason.PASSWORD_CHANGED);
    }

    @Test
    void invalidatesTheUnusedResetTokensSoAnOlderResetLinkCannotOverwriteTheNewPassword() {
        lockedAccount(user);
        when(users.bumpAuthVersion(userId)).thenReturn(1);
        when(passwordEncoder.matches("OldPass1!", "old-bcrypt-hash")).thenReturn(true);
        when(passwordEncoder.encode("NewPass2@")).thenReturn("new-bcrypt-hash");

        service.changePassword(userId, new ChangePasswordRequest("OldPass1!", "NewPass2@"));

        verify(resetTokens).invalidateActiveOfUser(userId, NOW);
    }

    @Test
    void aWrongCurrentPasswordLeavesTheResetTokensAlone() {
        lockedAccount(user);
        when(passwordEncoder.matches("Wrong1!", "old-bcrypt-hash")).thenReturn(false);

        assertThatThrownBy(() -> service.changePassword(userId, new ChangePasswordRequest("Wrong1!", "NewPass2@")))
                .isInstanceOf(ApiException.class);

        verifyNoInteractions(resetTokens);
    }

    @Test
    void bumpsTheSessionVersionAfterTheNewHashIsSavedSoOldAccessTokensStopWorking() {
        lockedAccount(user);
        when(passwordEncoder.matches("OldPass1!", "old-bcrypt-hash")).thenReturn(true);
        when(passwordEncoder.encode("NewPass2@")).thenReturn("new-bcrypt-hash");
        when(users.bumpAuthVersion(userId)).thenReturn(1);

        service.changePassword(userId, new ChangePasswordRequest("OldPass1!", "NewPass2@"));

        // The bump flushes pending changes, so it must come after the hash is set and saved.
        InOrder order = inOrder(users, refreshTokens);
        order.verify(users).save(user);
        order.verify(refreshTokens).revokeAllOfUser(userId, RevocationReason.PASSWORD_CHANGED);
        order.verify(users).bumpAuthVersion(userId);
    }

    @Test
    void failsAndNeverBumpsWhenTheAccountVanishedBeforeTheBump() {
        lockedAccount(user);
        when(passwordEncoder.matches("OldPass1!", "old-bcrypt-hash")).thenReturn(true);
        when(passwordEncoder.encode("NewPass2@")).thenReturn("new-bcrypt-hash");
        when(users.bumpAuthVersion(userId)).thenReturn(0);

        assertError(new ChangePasswordRequest("OldPass1!", "NewPass2@"), HttpStatus.NOT_FOUND, "USER_NOT_FOUND");
    }

    @Test
    void throws404WhenUserDoesNotExist() {
        when(users.lockById(userId)).thenReturn(Optional.empty());

        assertError(new ChangePasswordRequest("OldPass1!", "NewPass2@"), HttpStatus.NOT_FOUND, "USER_NOT_FOUND");
        verifyNoInteractions(passwordEncoder, refreshTokens);
    }

    @Test
    void throws401WhenCurrentPasswordIsWrong() {
        lockedAccount(user);
        when(passwordEncoder.matches("WrongPass1!", "old-bcrypt-hash")).thenReturn(false);

        assertError(new ChangePasswordRequest("WrongPass1!", "NewPass2@"), HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
        verify(users, never()).save(any());
        verify(users, never()).bumpAuthVersion(any());
        verifyNoInteractions(refreshTokens);
    }

    @Test
    void throws401WhenCurrentPasswordExceeds72Bytes() {
        String tooLong = "A1!" + "x".repeat(70);
        lockedAccount(user);

        assertError(new ChangePasswordRequest(tooLong, "NewPass2@"), HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
        verify(passwordEncoder, never()).matches(any(), any());
        verify(users, never()).save(any());
        verify(users, never()).bumpAuthVersion(any());
        verifyNoInteractions(refreshTokens);
    }

    @Test
    void throws400WhenNewPasswordMatchesCurrentPassword() {
        lockedAccount(user);
        when(passwordEncoder.matches("SamePass1!", "old-bcrypt-hash")).thenReturn(true);

        assertError(new ChangePasswordRequest("SamePass1!", "SamePass1!"), HttpStatus.BAD_REQUEST, "SAME_PASSWORD");
        verify(users, never()).save(any());
        verify(users, never()).bumpAuthVersion(any());
        verifyNoInteractions(refreshTokens);
    }

    @Test
    void refusesTheSixthAttemptInAMinuteBeforeAnyPasswordHashing() {
        lockedAccount(user);
        when(passwordEncoder.matches("Wrong1!", "old-bcrypt-hash")).thenReturn(false);
        ChangePasswordRequest guess = new ChangePasswordRequest("Wrong1!", "NewPass2@");

        for (int attempt = 1; attempt <= 5; attempt++) {
            assertError(guess, HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
        }

        // The 6th call is refused even before BCrypt runs, so guessing cannot also burn CPU.
        assertError(guess, HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMIT_EXCEEDED");
        verify(passwordEncoder, org.mockito.Mockito.times(5)).matches("Wrong1!", "old-bcrypt-hash");
    }

    @Test
    void theAttemptBudgetBelongsToTheUserNotToTheService() {
        lockedAccount(user);
        when(passwordEncoder.matches("Wrong1!", "old-bcrypt-hash")).thenReturn(false);
        for (int attempt = 1; attempt <= 5; attempt++) {
            assertError(new ChangePasswordRequest("Wrong1!", "NewPass2@"), HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
        }

        UUID other = UUID.randomUUID();
        UserEntity otherUser = new UserEntity();
        otherUser.setId(other);
        otherUser.setPasswordHash("other-hash");
        lockedAccount(otherUser);
        when(passwordEncoder.matches("Wrong1!", "other-hash")).thenReturn(false);

        assertThatThrownBy(() -> service.changePassword(other, new ChangePasswordRequest("Wrong1!", "NewPass2@")))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("INVALID_CREDENTIALS"));
    }

    @Test
    void anAccountLockedAfterTheTokenWasAcceptedCannotChangeItsPassword() {
        user.setStatus(AccountStatus.LOCKED);
        lockedAccount(user);

        assertError(new ChangePasswordRequest("OldPass1!", "NewPass2@"), HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED");
        verifyNoInteractions(passwordEncoder, refreshTokens);
    }

    /** The row lock succeeds and the account read under it is {@code account}. */
    private void lockedAccount(UserEntity account) {
        when(users.lockById(account.getId())).thenReturn(Optional.of(account.getId()));
        when(users.findById(account.getId())).thenReturn(Optional.of(account));
    }

    private void assertError(ChangePasswordRequest request, HttpStatus expectedStatus, String expectedCode) {
        assertThatThrownBy(() -> service.changePassword(userId, request))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(expectedStatus);
                    assertThat(e.getCode()).isEqualTo(expectedCode);
                });
    }
}