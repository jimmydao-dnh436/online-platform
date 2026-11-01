package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.project.online_platform.pkg.exception.ApiException;
import com.project.online_platform.user.dto.ProfileResponse;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.PlatformRole;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class ProfileServiceTest {

    @Mock
    private UserRepository users;
    @InjectMocks
    private ProfileService service;

    @Test
    void returnsTheSafeFieldsOfTheAccount() {
        UserEntity user = new UserEntity();
        user.setId(UUID.randomUUID());
        user.setUsername("NguyenVanA");
        user.setEmail("learner@example.com");
        user.setDisplayName("Nguyen Van A");
        user.setPasswordHash("$2a$10$never-returned");
        user.setPlatformRole(PlatformRole.USER);
        user.setStatus(AccountStatus.LOCKED);
        user.setCreatedAt(Instant.parse("2026-09-30T08:15:00Z"));
        when(users.findById(user.getId())).thenReturn(Optional.of(user));

        ProfileResponse profile = service.getProfile(user.getId());

        assertThat(profile.id()).isEqualTo(user.getId());
        assertThat(profile.username()).isEqualTo("NguyenVanA");
        assertThat(profile.email()).isEqualTo("learner@example.com");
        assertThat(profile.displayName()).isEqualTo("Nguyen Van A");
        assertThat(profile.platformRole()).isEqualTo(PlatformRole.USER);
        // A locked account with a still-valid token is shown as locked, not hidden.
        assertThat(profile.status()).isEqualTo(AccountStatus.LOCKED);
        assertThat(profile.createdAt()).isEqualTo(Instant.parse("2026-09-30T08:15:00Z"));
        assertThat(profile.toString()).doesNotContain("never-returned");
    }

    @Test
    void aDeletedAccountIsNotFound() {
        UUID id = UUID.randomUUID();
        when(users.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getProfile(id))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.getCode()).isEqualTo("USER_NOT_FOUND");
                });
    }
}
