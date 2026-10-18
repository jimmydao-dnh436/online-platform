package com.project.online_platform.admin.service;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.admin.AdminEvents;
import com.project.online_platform.admin.dto.ChangeAccountStatusRequest.AccountStatus;
import com.project.online_platform.admin.exception.AdminErrors;
import com.project.online_platform.shared.contract.AccountAdministration;
import com.project.online_platform.shared.contract.UserAccountView;

/** UC-ADM-01 Manage user accounts (FR-ADM-01 list and search, FR-ADM-02 lock and unlock). */
@Service
public class UserAdministrationService {

    private final ObjectProvider<AccountAdministration> accounts;
    private final AuditLogService auditLog;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public UserAdministrationService(ObjectProvider<AccountAdministration> accounts, AuditLogService auditLog,
            ApplicationEventPublisher events, Clock clock) {
        this.accounts = accounts;
        this.auditLog = auditLog;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<UserAccountView> search(String query, AccountStatus status, Pageable pageable) {
        return accounts().searchUsers(query == null || query.isBlank() ? null : query.trim(),
                status == null ? null : status.name(), pageable);
    }

    @Transactional(readOnly = true)
    public UserAccountView get(UUID userId) {
        return accounts().findUser(userId).orElseThrow(AdminErrors::userNotFound);
    }

    /**
     * FR-ADM-02. Idempotent: asking for the current status changes nothing and writes no audit entry.
     * The status change and its audit entry are committed together (NFR-REL-03).
     */
    @Transactional
    public UserAccountView changeStatus(UUID adminId, UUID userId, AccountStatus newStatus, String reason) {
        AccountAdministration accountApi = accounts();
        UserAccountView user = accountApi.findUser(userId).orElseThrow(AdminErrors::userNotFound);
        if (user.status().equals(newStatus.name())) {
            return user;
        }
        if (newStatus == AccountStatus.LOCKED) {
            if (userId.equals(adminId)) {
                throw AdminErrors.cannotLockSelf();
            }
            if (user.isAdmin()) {
                throw AdminErrors.cannotLockAdmin();
            }
        }
        UserAccountView updated = accountApi.changeStatus(userId, newStatus.name());
        auditLog.record(adminId, newStatus == AccountStatus.LOCKED ? "ACCOUNT_LOCKED" : "ACCOUNT_UNLOCKED",
                "ACCOUNT", userId.toString(), reason, Map.of("before", user.status(), "after", updated.status()));
        events.publishEvent(new AdminEvents.AccountStatusChanged(userId, updated.status(), adminId, clock.instant()));
        return updated;
    }

    private AccountAdministration accounts() {
        AccountAdministration api = accounts.getIfAvailable();
        if (api == null) {
            throw AdminErrors.featureNotReady("account");
        }
        return api;
    }
}
