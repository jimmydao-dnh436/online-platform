package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.PlatformRole;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class AdminSeederTest {

    @Mock
    private UserRepository users;
    @Mock
    private PasswordEncoder passwordEncoder;

    private AdminSeeder seeder(String email, String username, String password) {
        return new AdminSeeder(users, passwordEncoder, email, username, password);
    }

    @Test
    void doesNothingWhenTheVariablesAreNotSet() {
        seeder("", "", "").run(null);

        verifyNoInteractions(users, passwordEncoder);
    }

    @Test
    void doesNothingWhenOnlySomeVariablesAreSet() {
        seeder("admin@example.com", "admin", " ").run(null);

        verifyNoInteractions(users, passwordEncoder);
    }

    @Test
    void createsAnActiveAdministratorWithAHashedPassword() {
        when(passwordEncoder.encode("S3curePass!")).thenReturn("hashed");

        seeder("admin@example.com", "admin", "S3curePass!").run(null);

        ArgumentCaptor<UserEntity> saved = ArgumentCaptor.forClass(UserEntity.class);
        verify(users).save(saved.capture());
        UserEntity admin = saved.getValue();
        assertThat(admin.getEmail()).isEqualTo("admin@example.com");
        assertThat(admin.getUsername()).isEqualTo("admin");
        assertThat(admin.getPasswordHash()).isEqualTo("hashed");
        assertThat(admin.getPlatformRole()).isEqualTo(PlatformRole.ADMIN);
        assertThat(admin.getStatus()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void doesNotCreateASecondAdministratorWhenTheEmailExists() {
        when(users.existsByEmail("admin@example.com")).thenReturn(true);

        seeder("admin@example.com", "admin", "S3curePass!").run(null);

        verify(users, never()).save(any());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void doesNotCreateAnAdministratorWhenTheUsernameIsTaken() {
        when(users.existsByUsernameCaseInsensitive("admin")).thenReturn(true);

        seeder("admin@example.com", "admin", "S3curePass!").run(null);

        verify(users, never()).save(any());
    }
}
