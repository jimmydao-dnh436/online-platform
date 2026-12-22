package com.project.online_platform.user.service;

import static com.project.online_platform.user.dto.AuthValidation.fitsBcryptLimit;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.project.online_platform.user.dto.ForgotPasswordRequest;
import com.project.online_platform.user.dto.ResetPasswordRequest;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.PasswordResetTokenEntity;
import com.project.online_platform.user.model.RevocationReason;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.PasswordResetTokenRepository;
import com.project.online_platform.user.repository.UserRepository;

@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final int TOKEN_BYTES = 32;
    private static final Duration RESET_TOKEN_TTL = Duration.ofMinutes(30);

    private final SecureRandom secureRandom = new SecureRandom();
    private final UserRepository users;
    private final PasswordResetTokenRepository resetTokens;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokens;
    private final PasswordResetEmailSender emailSender;
    private final Clock clock;

    public PasswordResetService(UserRepository users, PasswordResetTokenRepository resetTokens,
                                PasswordEncoder passwordEncoder, RefreshTokenService refreshTokens,
                                PasswordResetEmailSender emailSender, Clock clock) {
        this.users = users;
        this.resetTokens = resetTokens;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokens = refreshTokens;
        this.emailSender = emailSender;
        this.clock = clock;
    }

    /**
     * Generates a single-use reset token, invalidates any earlier unused reset tokens of the account, and sends
     * the mail strictly after the transaction commits.
     * <p>
     * Uses {@link TransactionSynchronizationManager} rather than {@code @TransactionalEventListener(AFTER_COMMIT)}
     * because {@code spring-modulith-starter-jpa} persists {@code @TransactionalEventListener} event payloads to
     * {@code event_publication} in plain text, whereas raw reset tokens must never be written to the database.
     * Delivery failures after commit are logged and swallowed so {@code POST /forgot-password} always answers 202.
     */
    @Transactional
    public void requestReset(ForgotPasswordRequest request) {
        String normalizedEmail = request.email() == null ? "" : request.email().trim();
        Optional<UserEntity> userOpt = users.findByEmail(normalizedEmail);
        // Status read again under the account lock: a concurrent lock must not be followed by a new reset token.
        if (userOpt.isEmpty() || users.lockById(userOpt.get().getId())
                .flatMap(users::findSessionRowById)
                .filter(row -> row.getStatus() != AccountStatus.LOCKED)
                .isEmpty()) {
            return;
        }

        UserEntity user = userOpt.get();
        Instant now = Instant.now(clock);
        resetTokens.invalidateActiveOfUser(user.getId(), now);

        byte[] randomBytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(randomBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        PasswordResetTokenEntity entity = new PasswordResetTokenEntity();
        entity.setUserId(user.getId());
        entity.setTokenHash(RefreshTokenService.hash(rawToken));
        entity.setExpiresAt(now.plus(RESET_TOKEN_TTL));
        resetTokens.save(entity);

        String targetEmail = user.getEmail();
        deliverAfterCommit(targetEmail, rawToken);
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        // ERROR 400 VALIDATION_ERROR: defence in depth, the request DTO already caps the password at 72 ASCII
        // characters. Checked first so a rejected password does not consume the reset token.
        if (!fitsBcryptLimit(request.newPassword())) {
            throw AuthErrors.passwordTooLong();
        }
        String tokenHash = RefreshTokenService.hash(request.resetToken());
        PasswordResetTokenEntity token = resetTokens.findByTokenHash(tokenHash)
                .orElseThrow(AuthErrors::invalidResetToken);

        Instant now = Instant.now(clock);
        if (token.getUsedAt() != null || !token.getExpiresAt().isAfter(now)) {
            throw AuthErrors.invalidResetToken();
        }

        // Locked before the account is read; markAsUsedIfActive below sees what committed before the lock.
        UserEntity user = users.lockById(token.getUserId())
                .flatMap(users::findById)
                .orElseThrow(AuthErrors::invalidResetToken);
        if (user.getStatus() == AccountStatus.LOCKED) {
            throw AuthErrors.accountLocked();
        }

        if (resetTokens.markAsUsedIfActive(token.getId(), now) != 1) {
            throw AuthErrors.invalidResetToken();
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        users.save(user);

        resetTokens.invalidateActiveOfUser(user.getId(), now);
        refreshTokens.revokeAllOfUser(user.getId(), RevocationReason.PASSWORD_RESET);
        // After the other writes: the bump flushes the new hash first, then increments atomically, so access
        // tokens issued before the reset are rejected at once.
        if (users.bumpAuthVersion(user.getId()) != 1) {
            throw AuthErrors.invalidResetToken();
        }
        SecurityEvents.record(SecurityEvents.Type.PASSWORD_RESET, user.getId());
    }

    private void deliverAfterCommit(String toEmail, String rawToken) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    sendSafely(toEmail, rawToken);
                }
            });
        } else {
            sendSafely(toEmail, rawToken);
        }
    }

    private void sendSafely(String toEmail, String rawToken) {
        try {
            emailSender.sendWithRetry(toEmail, rawToken);
        } catch (RuntimeException ex) {
            log.error("Password reset email delivery failed after exhausting retries", ex);
        }
    }
}
