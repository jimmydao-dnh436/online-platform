package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.PlatformRole;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class AuthUserDetailsServiceTest {

    @Mock
    private UserRepository users;
    @InjectMocks
    private AuthUserDetailsService service;

    @Test
    void mapsAnAccountToUserDetailsWithRolePrefix() {
        UserEntity entity = entity(PlatformRole.ADMIN, AccountStatus.ACTIVE);
        when(users.findByEmail("admin@example.com")).thenReturn(Optional.of(entity));

        UserDetails details = service.loadUserByUsername("admin@example.com");

        assertThat(details).isInstanceOfSatisfying(AuthUserDetails.class, d -> {
            assertThat(d.id()).isEqualTo(entity.getId());
            assertThat(d.locked()).isFalse();
            assertThat(d.authVersion()).isEqualTo(5);
        });
        assertThat(details.getUsername()).isEqualTo("admin@example.com");
        assertThat(details.getPassword()).isEqualTo("hash");
        assertThat(details.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_ADMIN");
    }

    @Test
    void lockedAccountIsFlaggedButStillLoadedAsNonLockedForSpring() {
        when(users.findByUsernameCaseInsensitive("someone"))
                .thenReturn(Optional.of(entity(PlatformRole.USER, AccountStatus.LOCKED)));

        UserDetails details = service.loadUserByUsername("someone");

        assertThat(((AuthUserDetails) details).locked()).isTrue();
        // Must stay true: Spring would check it before the password and reveal the lock to anyone.
        assertThat(details.isAccountNonLocked()).isTrue();
    }

    @Test
    void unknownIdentifierThrowsUsernameNotFound() {
        when(users.findByUsernameCaseInsensitive("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.loadUserByUsername("ghost")).isInstanceOf(UsernameNotFoundException.class);
    }

    @Test
    void toStringNeverContainsThePasswordHash() {
        AuthUserDetails details = new AuthUserDetails(UUID.randomUUID(), "a@b.c", "secret-hash", PlatformRole.USER, false, 0);

        assertThat(details.toString()).doesNotContain("secret-hash");
    }

    private static UserEntity entity(PlatformRole role, AccountStatus status) {
        UserEntity entity = new UserEntity();
        entity.setId(UUID.randomUUID());
        entity.setUsername("someone");
        entity.setEmail("admin@example.com");
        entity.setPasswordHash("hash");
        entity.setPlatformRole(role);
        entity.setStatus(status);
        entity.setAuthVersion(5);
        return entity;
    }
}
