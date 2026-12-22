package com.project.online_platform.shared.contract;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * What the Administration module needs from the user module for UC-ADM-01.
 * <p>
 * Implemented by the user module. It lives in the shared kernel so that admin does not depend on the user module
 * and the user module does not depend on admin. Without a bean, the admin endpoints that need it answer
 * 503 FEATURE_NOT_READY.
 */
public interface AccountAdministration {

    /**
     * FR-ADM-01: accounts whose username, email or display name contains {@code query}, ignoring case, newest
     * first. A null or blank query, or a null status, means no filter on that part.
     *
     * @throws IllegalArgumentException if status is not null, ACTIVE or LOCKED
     */
    Page<UserAccountView> searchUsers(String query, String status, Pageable pageable);

    Optional<UserAccountView> findUser(UUID userId);

    /**
     * {@link #findUser} that also holds the account's row lock until the caller's transaction ends. A caller that
     * decides from the current state whether to change it must read it this way, or two callers both act on it.
     */
    Optional<UserAccountView> lockUser(UUID userId);

    /**
     * FR-ADM-02: set status ACTIVE or LOCKED. Locking must also revoke the user's refresh tokens
     * (the account can no longer refresh, FR-ACC-12).
     *
     * @throws IllegalArgumentException if newStatus is not ACTIVE or LOCKED
     */
    UserAccountView changeStatus(UUID userId, String newStatus);
}
