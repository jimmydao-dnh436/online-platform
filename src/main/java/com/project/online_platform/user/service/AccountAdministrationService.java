package com.project.online_platform.user.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.shared.contract.AccountAdministration;
import com.project.online_platform.shared.contract.UserAccountView;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.RevocationReason;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.PasswordResetTokenRepository;
import com.project.online_platform.user.repository.UserRepository;

/**
 * The user module's side of {@link AccountAdministration} (UC-ADM-01): the Administration module lists accounts
 * and locks or unlocks them through this class, without depending on the user module.
 * <p>
 * Only the account data is handled here. The rules about who may be locked (never an administrator, never the
 * caller) and the audit entry stay in the Administration module, which calls {@link #findUser} first.
 */
@Service
class AccountAdministrationService implements AccountAdministration {

    private final UserRepository users;
    private final RefreshTokenService refreshTokenService;
    private final PasswordResetTokenRepository resetTokens;
    private final Clock clock;

    AccountAdministrationService(UserRepository users, RefreshTokenService refreshTokenService,
            PasswordResetTokenRepository resetTokens, Clock clock) {
        this.users = users;
        this.refreshTokenService = refreshTokenService;
        this.resetTokens = resetTokens;
        this.clock = clock;
    }

    /** FR-ADM-01. The matching rules are those of {@link UserRepository#searchForAdministration}. */
    @Override
    @Transactional(readOnly = true)
    public Page<UserAccountView> searchUsers(String query, String status, Pageable pageable) {
        AccountStatus wanted = status == null ? null : AccountStatus.valueOf(status);
        return users.searchForAdministration(query, wanted, pageable).map(AccountAdministrationService::toView);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserAccountView> findUser(UUID userId) {
        return users.findById(userId).map(AccountAdministrationService::toView);
    }

    @Override
    @Transactional
    public Optional<UserAccountView> lockUser(UUID userId) {
        return users.lockById(userId).flatMap(users::findById).map(AccountAdministrationService::toView);
    }

    /**
     * FR-ADM-02. Locking also revokes every refresh token of the account (FR-ACC-12) and increments its session
     * version, so it cannot get a new access token and the access token it already holds is rejected at once. Unused
     * password-reset tokens are invalidated, so an old reset link does not work after an unlock.
     * Unlocking changes only the status: it neither bumps the version nor brings the revoked tokens back, so the
     * user logs in again.
     *
     * @throws com.project.online_platform.shared.error.ApiException {@code 404 USER_NOT_FOUND} when there is no
     *         live account with this id
     */
    @Override
    @Transactional
    public UserAccountView changeStatus(UUID userId, String newStatus) {
        AccountStatus status = AccountStatus.valueOf(newStatus);
        // ERROR 404 USER_NOT_FOUND
        UserEntity user = users.lockById(userId).flatMap(users::findById).orElseThrow(AuthErrors::userNotFound);
        user.setStatus(status);
        if (status == AccountStatus.LOCKED) {
            refreshTokenService.revokeAllOfUser(userId, RevocationReason.ACCOUNT_LOCKED);
            resetTokens.invalidateActiveOfUser(userId, Instant.now(clock));
            // The bump flushes the new status first. The entity is detached afterwards, but toView only reads it.
            if (users.bumpAuthVersion(userId) != 1) {
                throw AuthErrors.userNotFound();
            }
        }
        return toView(user);
    }

    private static UserAccountView toView(UserEntity user) {
        return new UserAccountView(user.getId(), user.getUsername(), user.getEmail(), user.getDisplayName(),
                user.getPlatformRole().name(), user.getStatus().name(), user.getCreatedAt());
    }
}
