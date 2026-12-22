package com.project.online_platform.user.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.shared.security.AccountSession;
import com.project.online_platform.shared.security.AccountSessionLookup;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.repository.UserRepository;

/**
 * The user module's side of {@link AccountSessionLookup}: one projection query by primary key on every
 * authenticated request. Package-private, so other modules only see the interface. Soft-deleted accounts are
 * invisible because of {@code @SQLRestriction} on the entity. There is deliberately no cache: a lock or a
 * password change must take effect on the very next request.
 */
@Service
class AccountSessionLookupService implements AccountSessionLookup {

    private final UserRepository users;

    AccountSessionLookupService(UserRepository users) {
        this.users = users;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AccountSession> find(UUID userId) {
        return users.findSessionRowById(userId)
                .map(row -> new AccountSession(row.getStatus() == AccountStatus.LOCKED, row.getAuthVersion()));
    }
}
