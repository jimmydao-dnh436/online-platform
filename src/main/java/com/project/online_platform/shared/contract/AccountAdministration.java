package com.project.online_platform.shared.contract;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * What the Administration module needs from the auth (account) module for UC-ADM-01.
 * <p>
 * <b>Implemented by the auth module (Hạnh, Phú)</b>, e.g.
 * {@code @Service class AccountAdministrationService implements AccountAdministration}.
 * It lives in the shared kernel so that admin does not depend on auth and auth does not depend on admin.
 * Until a bean exists, the admin endpoints that need it answer 503 FEATURE_NOT_READY.
 */
public interface AccountAdministration {

    /** FR-ADM-01: search by username, email or display name (contains, ignoring case); status may be null. */
    Page<UserAccountView> searchUsers(String query, String status, Pageable pageable);

    Optional<UserAccountView> findUser(UUID userId);

    /**
     * FR-ADM-02: set status ACTIVE or LOCKED. Locking must also revoke the user's refresh tokens
     * (the account can no longer refresh, FR-ACC-12).
     */
    UserAccountView changeStatus(UUID userId, String newStatus);
}
