package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.SQLException;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.project.online_platform.pkg.exception.ApiException;
import com.project.online_platform.user.dto.ProfileResponse;
import com.project.online_platform.user.dto.RegisterRequest;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.PlatformRole;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class RegisterServiceTest {

    private static final RegisterRequest REQUEST =
            new RegisterRequest("NguyenVanA", "learner@example.com", "S3curePass!", "Nguyen Van A");

    @Mock
    private UserRepository users;
    @Mock
    private PasswordEncoder passwordEncoder;
    private RegisterService service() {
        return new RegisterService(users, passwordEncoder);
    }

    @Test
    void savesUserWithDefaultsAndHashedPasswordAndReturnsTheSafeProfile() {
        when(passwordEncoder.encode("S3curePass!")).thenReturn("hashed");

        ProfileResponse result = service().register(REQUEST);

        // The response describes the new account but carries no token: the user logs in separately.
        assertThat(result.username()).isEqualTo("NguyenVanA");
        assertThat(result.email()).isEqualTo("learner@example.com");
        assertThat(result.platformRole()).isEqualTo(PlatformRole.USER);
        assertThat(result.status()).isEqualTo(AccountStatus.ACTIVE);
        ArgumentCaptor<UserEntity> saved = ArgumentCaptor.forClass(UserEntity.class);
        verify(users).saveAndFlush(saved.capture());
        UserEntity user = saved.getValue();
        assertThat(user.getUsername()).isEqualTo("NguyenVanA");
        assertThat(user.getEmail()).isEqualTo("learner@example.com");
        assertThat(user.getDisplayName()).isEqualTo("Nguyen Van A");
        assertThat(user.getPasswordHash()).isEqualTo("hashed");
        assertThat(user.getPlatformRole()).isEqualTo(PlatformRole.USER);
        assertThat(user.getStatus()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void rejectsExistingEmailBeforeHashingOrSaving() {
        when(users.existsByEmail("learner@example.com")).thenReturn(true);

        assertConflict(REQUEST, "EMAIL_ALREADY_EXISTS");

        verify(passwordEncoder, never()).encode(any());
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void rejectsExistingUsernameBeforeHashingOrSaving() {
        when(users.existsByUsernameCaseInsensitive("NguyenVanA")).thenReturn(true);

        assertConflict(REQUEST, "USERNAME_ALREADY_EXISTS");

        verify(passwordEncoder, never()).encode(any());
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void translatesEmailRaceLostToTheUniqueIndex() {
        when(users.saveAndFlush(any(UserEntity.class))).thenThrow(violationOf("uq_users_email"));

        assertConflict(REQUEST, "EMAIL_ALREADY_EXISTS");
    }

    @Test
    void translatesUsernameRaceLostToTheUniqueIndex() {
        when(users.saveAndFlush(any(UserEntity.class))).thenThrow(violationOf("uq_users_username"));

        assertConflict(REQUEST, "USERNAME_ALREADY_EXISTS");
    }

    @Test
    void rethrowsViolationsItDoesNotRecognise() {
        DataIntegrityViolationException unknown = violationOf("ck_users_status");
        when(users.saveAndFlush(any(UserEntity.class))).thenThrow(unknown);

        assertThatThrownBy(() -> service().register(REQUEST)).isSameAs(unknown);
    }

    private void assertConflict(RegisterRequest request, String expectedCode) {
        assertThatThrownBy(() -> service().register(request))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getCode()).isEqualTo(expectedCode);
                });
    }

    /** Mimics what Spring throws when PostgreSQL rejects an insert because of a named constraint. */
    private static DataIntegrityViolationException violationOf(String constraintName) {
        return new DataIntegrityViolationException("could not execute statement",
                new ConstraintViolationException("duplicate key", new SQLException("23505"), constraintName));
    }
}
