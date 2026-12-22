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

import java.util.Optional;
import org.slf4j.LoggerFactory;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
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
        when(users.findByEmail("admin@example.com")).thenReturn(Optional.of(account(PlatformRole.ADMIN)));

        seeder("admin@example.com", "admin", "S3curePass!").run(null);

        verify(users, never()).save(any());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void doesNotCreateAnAdministratorWhenTheUsernameIsTaken() {
        when(users.findByUsernameCaseInsensitive("admin")).thenReturn(Optional.of(account(PlatformRole.ADMIN)));

        seeder("admin@example.com", "admin", "S3curePass!").run(null);

        verify(users, never()).save(any());
    }

    /** Somebody registered the configured name first: nothing is promoted, but the operator has to know. */
    @Test
    void warnsWhenTheConfiguredAccountExistsButIsNotAnAdministrator() {
        when(users.findByEmail("admin@example.com")).thenReturn(Optional.of(account(PlatformRole.USER)));
        Logger logger = (Logger) LoggerFactory.getLogger(AdminSeeder.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            seeder("admin@example.com", "admin", "S3curePass!").run(null);
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).doesNotContain("admin@example.com");
        });
        verify(users, never()).save(any());
    }

    private static UserEntity account(PlatformRole role) {
        UserEntity user = new UserEntity();
        user.setPlatformRole(role);
        return user;
    }
}
