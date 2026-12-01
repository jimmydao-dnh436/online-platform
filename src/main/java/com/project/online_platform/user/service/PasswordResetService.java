package com.project.online_platform.user.service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.user.dto.ForgotPasswordRequest;
import com.project.online_platform.user.dto.ResetPasswordRequest;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.PasswordResetTokenEntity;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.PasswordResetTokenRepository;
import com.project.online_platform.user.repository.UserRepository;

@Service
public class PasswordResetService {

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

    @Transactional
    public void requestReset(ForgotPasswordRequest request) {
        Optional<UserEntity> userOpt = users.findByEmail(request.email());
        if (userOpt.isEmpty() || userOpt.get().getStatus() == AccountStatus.LOCKED) {
            return;
        }

        UserEntity user = userOpt.get();
        byte[] randomBytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(randomBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        PasswordResetTokenEntity entity = new PasswordResetTokenEntity();
        entity.setUserId(user.getId());
        entity.setTokenHash(RefreshTokenService.hash(rawToken));
        entity.setExpiresAt(Instant.now(clock).plus(RESET_TOKEN_TTL));
        resetTokens.save(entity);

        emailSender.sendWithRetry(user.getEmail(), rawToken);
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String tokenHash = RefreshTokenService.hash(request.resetToken());
        PasswordResetTokenEntity token = resetTokens.findByTokenHash(tokenHash)
                .orElseThrow(AuthErrors::invalidResetToken);

        Instant now = Instant.now(clock);
        if (token.getUsedAt() != null || !token.getExpiresAt().isAfter(now)) {
            throw AuthErrors.invalidResetToken();
        }

        UserEntity user = users.findById(token.getUserId())
                .orElseThrow(AuthErrors::invalidResetToken);
        if (user.getStatus() == AccountStatus.LOCKED) {
            throw AuthErrors.accountLocked();
        }

        if (resetTokens.markAsUsedIfActive(token.getId(), now) != 1) {
            throw AuthErrors.invalidResetToken();
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        users.save(user);

        refreshTokens.revokeAllOfUser(user.getId());
    }
}