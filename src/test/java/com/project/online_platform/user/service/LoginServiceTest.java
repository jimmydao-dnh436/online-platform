package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.lenient;
import org.slf4j.LoggerFactory;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.user.dto.AuthResponse;
import com.project.online_platform.user.dto.LoginRequest;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.UserRepository;

/**
 * Uses the real Spring Security pieces (ProviderManager, DaoAuthenticationProvider, our UserDetailsService)
 * wired by hand, with only the repository and the token issuer mocked. This is the same chain Spring Boot
 * builds at runtime, so it checks how our service reacts to Spring's real exceptions.
 */
@ExtendWith(MockitoExtension.class)
class LoginServiceTest {

    private static final String PASSWORD = "S3curePass!";

    @Mock
    private UserRepository users;
    @Mock
    private TokenIssuer tokenIssuer;

    // A real encoder with the lowest cost keeps the tests fast while still checking real BCrypt hashes.
    private final PasswordEncoder passwordEncoder = spy(new BCryptPasswordEncoder(4));

    private LoginService service;
    private UserEntity user;

    @BeforeEach
    void setUp() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(new AuthUserDetailsService(users));
        provider.setPasswordEncoder(passwordEncoder);
        service = new LoginService(new ProviderManager(provider), tokenIssuer, users);

        user = new UserEntity();
        user.setId(UUID.randomUUID());
        user.setUsername("NguyenVanA");
        user.setEmail("learner@example.com");
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setAuthVersion(3);
    }

    @Test
    void logsInWithUsernameCaseInsensitiveLookup() {
        AuthResponse tokens = AuthResponse.bearer("access", "refresh", 900);
        when(users.findByUsernameCaseInsensitive("nguyenvana")).thenReturn(Optional.of(user));
        currentAccountIs(AccountStatus.ACTIVE, 3);
        when(tokenIssuer.issueFor(user.getId(), user.getEmail(), user.getPlatformRole(), 3)).thenReturn(tokens);

        AuthResponse result = service.login(new LoginRequest("nguyenvana", PASSWORD));

        assertThat(result).isSameAs(tokens);
        verify(users, never()).findByEmail(any());
    }

    @Test
    void identifierWithAtSignIsLookedUpAsEmail() {
        AuthResponse tokens = AuthResponse.bearer("access", "refresh", 900);
        when(users.findByEmail("learner@example.com")).thenReturn(Optional.of(user));
        currentAccountIs(AccountStatus.ACTIVE, 3);
        when(tokenIssuer.issueFor(user.getId(), user.getEmail(), user.getPlatformRole(), 3)).thenReturn(tokens);

        AuthResponse result = service.login(new LoginRequest("learner@example.com", PASSWORD));

        assertThat(result).isSameAs(tokens);
        verify(users, never()).findByUsernameCaseInsensitive(any());
    }

    @Test
    void unknownIdentifierIsInvalidCredentialsButStillHashesToKeepTimingEqual() {
        when(users.findByUsernameCaseInsensitive("ghost")).thenReturn(Optional.empty());

        assertError(new LoginRequest("ghost", PASSWORD), HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");

        // Spring's provider compares against a placeholder hash, so this case costs as much as a wrong password.
        verify(passwordEncoder).matches(eq(PASSWORD), anyString());
        verify(tokenIssuer, never()).issueFor(any(), any(), any(), anyInt());
    }

    @Test
    void wrongPasswordIsInvalidCredentials() {
        when(users.findByUsernameCaseInsensitive("NguyenVanA")).thenReturn(Optional.of(user));

        assertError(new LoginRequest("NguyenVanA", "Wrong1!pass"), HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
        verify(tokenIssuer, never()).issueFor(any(), any(), any(), anyInt());
    }

    @Test
    void lockedAccountWithCorrectPasswordIsForbidden() {
        user.setStatus(AccountStatus.LOCKED);
        when(users.findByUsernameCaseInsensitive("NguyenVanA")).thenReturn(Optional.of(user));
        currentAccountIs(AccountStatus.LOCKED, 3);

        assertError(new LoginRequest("NguyenVanA", PASSWORD), HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED");
        verify(tokenIssuer, never()).issueFor(any(), any(), any(), anyInt());
    }

    @Test
    void lockedAccountWithWrongPasswordDoesNotRevealTheLock() {
        user.setStatus(AccountStatus.LOCKED);
        when(users.findByUsernameCaseInsensitive("NguyenVanA")).thenReturn(Optional.of(user));

        assertError(new LoginRequest("NguyenVanA", "Wrong1!pass"), HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
    }

    @Test
    void passwordLongerThan72BytesIsRejectedWithoutLookupOrHashing() {
        String tooLong = "A1!" + "x".repeat(70);

        assertError(new LoginRequest("NguyenVanA", tooLong), HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
        verifyNoInteractions(users);
        verify(passwordEncoder, never()).matches(eq(tooLong), anyString());
    }

    @Test
    void aPasswordReplacedWhileItWasBeingCheckedGetsNoSession() {
        when(users.findByUsernameCaseInsensitive("NguyenVanA")).thenReturn(Optional.of(user));
        currentAccountIs(AccountStatus.ACTIVE, 4);

        assertError(new LoginRequest("NguyenVanA", PASSWORD), HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
        verify(tokenIssuer, never()).issueFor(any(), any(), any(), anyInt());
    }

    @Test
    void aFailedLoginIsLoggedWithTheUserIdButWithoutWhatWasTyped() {
        when(users.findByEmail("learner@example.com")).thenReturn(Optional.of(user));
        Logger logger = (Logger) LoggerFactory.getLogger(SecurityEvents.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            assertError(new LoginRequest("learner@example.com", "Wrong1!pass"), HttpStatus.UNAUTHORIZED,
                    "INVALID_CREDENTIALS");
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list).extracting(ILoggingEvent::getFormattedMessage)
                .containsExactly("security_event=LOGIN_FAILED userId=" + user.getId());
    }

    /** What is read under the account lock after the password has been checked. */
    private void currentAccountIs(AccountStatus status, int authVersion) {
        UserRepository.SessionRow row = mock(UserRepository.SessionRow.class);
        when(row.getStatus()).thenReturn(status);
        // Not read when the account is locked.
        lenient().when(row.getAuthVersion()).thenReturn(authVersion);
        when(users.lockById(user.getId())).thenReturn(Optional.of(user.getId()));
        when(users.findSessionRowById(user.getId())).thenReturn(Optional.of(row));
    }

    private void assertError(LoginRequest request, HttpStatus status, String code) {
        assertThatThrownBy(() -> service.login(request))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(status);
                    assertThat(e.getCode()).isEqualTo(code);
                });
    }
}
