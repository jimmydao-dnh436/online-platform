package com.project.online_platform.admin.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import com.project.online_platform.admin.dto.ChangeAccountStatusRequest.AccountStatus;
import com.project.online_platform.shared.contract.AccountAdministration;
import com.project.online_platform.shared.contract.UserAccountView;
import com.project.online_platform.shared.error.ApiException;

/** UC-ADM-01 Manage user accounts. */
class UserAdministrationServiceTest {

    private final AdminTestSupport t = new AdminTestSupport();
    private final UUID admin = UUID.randomUUID();
    private final UUID otherAdmin = UUID.randomUUID();
    private final UUID user = UUID.randomUUID();
    private final Map<UUID, UserAccountView> users = new HashMap<>();
    private final AccountAdministration accounts = mock(AccountAdministration.class);
    private final UserAdministrationService service =
            new UserAdministrationService(AdminTestSupport.provider(accounts), t.auditLog, t.events::add, AdminTestSupport.CLOCK);

    UserAdministrationServiceTest() {
        users.put(admin, view(admin, "ADMIN", "ACTIVE"));
        users.put(otherAdmin, view(otherAdmin, "ADMIN", "ACTIVE"));
        users.put(user, view(user, "USER", "ACTIVE"));
        when(accounts.findUser(any())).thenAnswer(inv -> Optional.ofNullable(users.get(inv.<UUID>getArgument(0))));
        when(accounts.changeStatus(any(), anyString())).thenAnswer(inv -> {
            UserAccountView u = users.get(inv.<UUID>getArgument(0));
            UserAccountView changed = view(u.id(), u.platformRole(), inv.getArgument(1));
            users.put(u.id(), changed);
            return changed;
        });
    }

    private static UserAccountView view(UUID id, String role, String status) {
        return new UserAccountView(id, "user-" + id.toString().substring(0, 4), "u@example.com", "User", role, status,
                AdminTestSupport.NOW);
    }

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    @Test
    void lockAndUnlockAreAudited() {
        assertEquals("LOCKED", service.changeStatus(admin, user, AccountStatus.LOCKED, "spam").status());
        assertEquals("ACCOUNT_LOCKED", t.lastAudit().getAction());
        assertEquals("spam", t.lastAudit().getReason());

        service.changeStatus(admin, user, AccountStatus.LOCKED, "again");
        assertEquals(1, t.auditRows.size(), "asking for the current status changes nothing");

        service.changeStatus(admin, user, AccountStatus.ACTIVE, null);
        assertEquals("ACCOUNT_UNLOCKED", t.lastAudit().getAction());
        assertEquals("LOCKED", t.lastAudit().getDetails().get("before"));
    }

    @Test
    void protectedAccounts() {
        assertCode("CANNOT_LOCK_SELF", () -> service.changeStatus(admin, admin, AccountStatus.LOCKED, null));
        assertCode("CANNOT_LOCK_ADMIN", () -> service.changeStatus(admin, otherAdmin, AccountStatus.LOCKED, null));
        assertCode("USER_NOT_FOUND", () -> service.changeStatus(admin, UUID.randomUUID(), AccountStatus.LOCKED, null));
    }

    @Test
    void protectedAccountsAreAlsoProtectedWhenUnlocking() {
        assertCode("CANNOT_LOCK_SELF", () -> service.changeStatus(admin, admin, AccountStatus.ACTIVE, null));
        users.put(otherAdmin, view(otherAdmin, "ADMIN", "LOCKED"));
        assertCode("CANNOT_LOCK_ADMIN", () -> service.changeStatus(admin, otherAdmin, AccountStatus.ACTIVE, null));
        assertEquals("LOCKED", users.get(otherAdmin).status());
        assertEquals(0, t.auditRows.size());
    }

    @Test
    void theEventCarriesTheReason() {
        service.changeStatus(admin, user, AccountStatus.LOCKED, " spam ");
        var event = (com.project.online_platform.admin.AdminEvents.AccountStatusChanged) t.events.get(0);
        assertEquals("spam", event.reason());
        assertEquals("LOCKED", event.newStatus());
    }

    @Test
    void answers503UntilTheAccountModuleProvidesTheContract() {
        var notReady = new UserAdministrationService(AdminTestSupport.provider(null), t.auditLog, t.events::add,
                AdminTestSupport.CLOCK);
        assertCode("FEATURE_NOT_READY", () -> notReady.search(null, null, null));
    }
}
