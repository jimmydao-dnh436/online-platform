package com.project.online_platform.user.service;

import static com.project.online_platform.user.dto.AuthValidation.fitsBcryptLimit;

import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.user.dto.ChangePasswordRequest;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.UserRepository;

/**
 * Use case: change the password of the logged-in user (UC-ACC-05).
 */
@Service
public class ChangePasswordService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshToken;

    public ChangePasswordService(UserRepository users,
                                 PasswordEncoder passwordEncoder,
                                 RefreshTokenService refreshToken){
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.refreshToken = refreshToken;
    }
    /**
     * Verifies the current password, updates the BCrypt hash, and revokes all active refresh tokens
     * of the user so other devices must sign in again with the new password. It also increments the session
     * version in the same transaction, so access tokens issued before the change are rejected at once.
     */
    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request){
        UserEntity user = users.findById(userId)
                .orElseThrow(AuthErrors::userNotFound);

        if (!fitsBcryptLimit(request.currentPassword())
                || !passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw AuthErrors.invalidCredentials();
        }

        if (request.currentPassword().equals(request.newPassword())){
            throw AuthErrors.samePassword();
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        users.save(user);

        refreshToken.revokeAllOfUser(userId);
        // After the other writes: the bump flushes the new hash first, then increments atomically.
        if (users.bumpAuthVersion(userId) != 1) {
            throw AuthErrors.userNotFound();
        }
    }
}
