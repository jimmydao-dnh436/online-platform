package com.project.online_platform.user.service;

import static com.project.online_platform.user.dto.AuthValidation.fitsBcryptLimit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.shared.security.KeyedRateLimiter;
import com.project.online_platform.user.dto.ChangePasswordRequest;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.RevocationReason;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.PasswordResetTokenRepository;
import com.project.online_platform.user.repository.UserRepository;

/**
 * Use case: change the password of the logged-in user (UC-ACC-05).
 */
@Service
public class ChangePasswordService {

    /** Attempts per user and minute. The route needs a bearer token, so it is limited by account, not by address. */
    static final int ATTEMPTS_PER_MINUTE = 5;

    /**
     * Every call counts, right or wrong: a stolen access token could otherwise be used to guess the current
     * password at BCrypt speed. Checked before any hashing so a refused call also costs no CPU.
     */
    private final KeyedRateLimiter<UUID> attempts;

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshToken;
    private final PasswordResetTokenRepository resetTokens;
    private final Clock clock;

    public ChangePasswordService(UserRepository users,
                                 PasswordEncoder passwordEncoder,
                                 RefreshTokenService refreshToken,
                                 PasswordResetTokenRepository resetTokens,
                                 Clock clock){
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.refreshToken = refreshToken;
        this.resetTokens = resetTokens;
        this.clock = clock;
        this.attempts = new KeyedRateLimiter<>(ATTEMPTS_PER_MINUTE, Duration.ofMinutes(1), Duration.ofMinutes(2), clock);
    }
    /**
     * Verifies the current password, updates the BCrypt hash, and revokes all active refresh tokens
     * and unused password-reset tokens of the user so other devices must sign in again with the new password. It also increments the session
     * version in the same transaction, so access tokens issued before the change are rejected at once.
     */
    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request){
        if (!attempts.tryAcquire(userId)) {
            // 429 RATE_LIMIT_EXCEEDED: same code as the pre-controller filter, so clients handle one error.
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMIT_EXCEEDED",
                    "Too many attempts. Try again in a minute.");
        }
        // Lock before reading: an administrator's lock cannot run between this read and the write below, so the
        // write cannot put the old status back.
        UserEntity user = users.lockById(userId)
                .flatMap(users::findById)
                .orElseThrow(AuthErrors::userNotFound);
        // ERROR 403 ACCOUNT_LOCKED: locked after the bearer token was accepted.
        if (user.getStatus() == AccountStatus.LOCKED) {
            throw AuthErrors.accountLocked();
        }

        if (!fitsBcryptLimit(request.currentPassword())
                || !passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw AuthErrors.invalidCredentials();
        }

        if (request.currentPassword().equals(request.newPassword())){
            throw AuthErrors.samePassword();
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        users.save(user);

        refreshToken.revokeAllOfUser(userId, RevocationReason.PASSWORD_CHANGED);
        // A reset link requested before this change (for example by someone who had read the mailbox earlier) must not
        // be able to overwrite the password the owner has just chosen.
        resetTokens.invalidateActiveOfUser(userId, Instant.now(clock));
        // After the other writes: the bump flushes the new hash first, then increments atomically.
        if (users.bumpAuthVersion(userId) != 1) {
            throw AuthErrors.userNotFound();
        }
        SecurityEvents.record(SecurityEvents.Type.PASSWORD_CHANGED, userId);
    }
}
