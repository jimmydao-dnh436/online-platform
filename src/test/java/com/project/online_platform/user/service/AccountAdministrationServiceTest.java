package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import com.project.online_platform.user.repository.PasswordResetTokenRepository;
import com.project.online_platform.user.model.RevocationReason;
import com.project.online_platform.shared.contract.UserAccountView;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.PlatformRole;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.UserRepository;

/** The search text itself is turned into a pattern by the repository: see UserRepositorySearchTest. */
@ExtendWith(MockitoExtension.class)
class AccountAdministrationServiceTest {

    private static final Pageable FIRST_PAGE = PageRequest.of(0, 20);
    private static final Instant CREATED_AT = Instant.parse("2026-09-30T08:15:00Z");

    @Mock
    private UserRepository users;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private PasswordResetTokenRepository resetTokens;

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");

    private AccountAdministrationService service;

    @BeforeEach
    void setUp() {
        service = new AccountAdministrationService(users, refreshTokenService, resetTokens,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void searchPassesTheTextAndTheStatusToTheRepository() {
        UserEntity user = account(PlatformRole.USER, AccountStatus.LOCKED);
        when(users.searchForAdministration("  Nguyen ", AccountStatus.LOCKED, FIRST_PAGE))
                .thenReturn(new PageImpl<>(List.of(user), FIRST_PAGE, 1));

        Page<UserAccountView> page = service.searchUsers("  Nguyen ", "LOCKED", FIRST_PAGE);

        assertThat(page.getContent()).extracting(UserAccountView::username).containsExactly("NguyenVanA");
        assertThat(page.getTotalElements()).isEqualTo(1);
    }

    @Test
    void noStatusMeansAnyStatus() {
        when(users.searchForAdministration(null, null, FIRST_PAGE)).thenReturn(Page.empty(FIRST_PAGE));

        assertThat(service.searchUsers(null, null, FIRST_PAGE).getContent()).isEmpty();
    }

    @Test
    void anUnknownStatusIsRefused() {
        UUID id = UUID.randomUUID();

        assertThatThrownBy(() -> service.searchUsers(null, "BANNED", FIRST_PAGE))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.changeStatus(id, "BANNED")).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(users, refreshTokenService);
    }

    @Test
    void findUserReturnsTheFieldsAnAdministratorSees() {
        UserEntity user = account(PlatformRole.ADMIN, AccountStatus.ACTIVE);
        when(users.findById(user.getId())).thenReturn(Optional.of(user));

        assertThat(service.findUser(user.getId())).contains(new UserAccountView(user.getId(), "NguyenVanA",
                "learner@example.com", "Nguyen Van A", "ADMIN", "ACTIVE", CREATED_AT));
    }

    @Test
    void lockingRevokesEveryRefreshTokenOfTheAccount() {
        UserEntity user = account(PlatformRole.USER, AccountStatus.ACTIVE);
        when(users.lockById(user.getId())).thenReturn(Optional.of(user.getId()));
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        when(users.bumpAuthVersion(user.getId())).thenReturn(1);

        UserAccountView view = service.changeStatus(user.getId(), "LOCKED");

        assertThat(user.getStatus()).isEqualTo(AccountStatus.LOCKED);
        assertThat(view.status()).isEqualTo("LOCKED");
        verify(refreshTokenService).revokeAllOfUser(user.getId(), RevocationReason.ACCOUNT_LOCKED);
        verify(resetTokens).invalidateActiveOfUser(user.getId(), NOW);
        // The access token the account already holds dies with the version bump.
        verify(users).bumpAuthVersion(user.getId());
    }

    @Test
    void unlockingLeavesTheTokensAlone() {
        UserEntity user = account(PlatformRole.USER, AccountStatus.LOCKED);
        when(users.lockById(user.getId())).thenReturn(Optional.of(user.getId()));
        when(users.findById(user.getId())).thenReturn(Optional.of(user));

        UserAccountView view = service.changeStatus(user.getId(), "ACTIVE");

        assertThat(view.status()).isEqualTo("ACTIVE");
        verifyNoInteractions(refreshTokenService, resetTokens);
        // Unlocking must not bump or restore anything: the lock already invalidated the old tokens.
        verify(users, never()).bumpAuthVersion(any());
    }

    @Test
    void anUnknownAccountIsNotFound() {
        UUID id = UUID.randomUUID();
        when(users.lockById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.changeStatus(id, "LOCKED"))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.getCode()).isEqualTo("USER_NOT_FOUND");
                });
        verifyNoInteractions(refreshTokenService);
        verify(users, never()).bumpAuthVersion(any());
    }

    private static UserEntity account(PlatformRole role, AccountStatus status) {
        UserEntity user = new UserEntity();
        user.setId(UUID.randomUUID());
        user.setUsername("NguyenVanA");
        user.setEmail("learner@example.com");
        user.setDisplayName("Nguyen Van A");
        user.setPasswordHash("$2a$10$never-returned");
        user.setPlatformRole(role);
        user.setStatus(status);
        user.setCreatedAt(CREATED_AT);
        return user;
    }
}
