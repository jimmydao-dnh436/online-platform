package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.project.online_platform.admin.dto.ChangeAccountStatusRequest;
import com.project.online_platform.admin.service.UserAdministrationService;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.shared.security.jwt.JwtUtils;
import com.project.online_platform.support.PostgresIntegrationTest;
import com.project.online_platform.user.dto.ChangePasswordRequest;
import com.project.online_platform.user.dto.ForgotPasswordRequest;
import com.project.online_platform.user.dto.LoginRequest;
import com.project.online_platform.user.dto.RefreshTokenRequest;
import com.project.online_platform.user.dto.ResetPasswordRequest;

/**
 * Sessions against concurrent account changes on a real PostgreSQL (FR-ACC-03: no session issued before a password
 * change, reset or lock survives it). A race is made deterministic in one of two ways: a spy pauses one use case in the
 * middle of its transaction, or the test itself holds the lock of the {@code users} row ("gate") until the use cases
 * under test are waiting for it.
 * <p>
 * The spies give this class a Spring context of its own; it is closed afterwards so that its connection pool does not
 * count against the database's connection limit for the rest of the run.
 */
@DirtiesContext
class AccountConcurrencyPostgresTest extends PostgresIntegrationTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    private static final String OLD_PASSWORD = "OldPass1!";
    private static final String NEW_PASSWORD = "NewPass2@";

    @Autowired
    private LoginService loginService;
    @Autowired
    private RefreshService refreshService;
    @Autowired
    private LogoutService logoutService;
    @Autowired
    private ChangePasswordService changePasswordService;
    @Autowired
    private PasswordResetService passwordResetService;
    @Autowired
    private UserAdministrationService administration;
    @Autowired
    private DataSource dataSource;

    @MockitoSpyBean
    private PasswordEncoder passwordEncoder;
    @MockitoSpyBean
    private JwtUtils jwtUtils;

    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private final List<UUID> users = new ArrayList<>();

    @AfterEach
    void removeSeededRows() {
        pool.shutdownNow();
        for (UUID user : users) {
            await().atMost(TIMEOUT).until(() -> count("SELECT count(*) FROM event_publication "
                    + "WHERE completion_date IS NULL AND serialized_event LIKE ?", "%" + user + "%") == 0);
            jdbc.update("DELETE FROM event_publication WHERE serialized_event LIKE ?", "%" + user + "%");
            jdbc.update("DELETE FROM audit_entry_details WHERE audit_entry_id IN "
                    + "(SELECT id FROM audit_entries WHERE actor_id = ? OR target_id = ?)", user, user);
            jdbc.update("DELETE FROM audit_entries WHERE actor_id = ? OR target_id = ?", user, user);
            jdbc.update("DELETE FROM password_reset_tokens WHERE user_id = ?", user);
            jdbc.update("DELETE FROM refresh_tokens WHERE user_id = ?", user);
            jdbc.update("DELETE FROM users WHERE id = ?", user);
        }
        users.clear();
    }

    // ------------------------------------------------------------------ sessions racing an account change

    @Test
    void aRefreshRacingAPasswordChangeLeavesNoLiveSession() throws Exception {
        UUID user = seedUser("USER");
        String refreshToken = login(user, OLD_PASSWORD);
        Pause pause = new Pause();
        // Pauses the refresh after it has consumed the old token and before its new one is committed.
        doAnswer(pause.afterRealCall()).when(jwtUtils).generateAccessToken(any(), any(), any(), anyInt());

        Future<Object> refresh = pool.submit(() -> refreshService.refresh(new RefreshTokenRequest(refreshToken)));
        pause.awaitReached();
        Future<Object> change = pool.submit(run(() -> changePassword(user)));
        awaitBlockedOrDone(change);
        pause.release();
        get(refresh);
        get(change);

        assertThat(liveSessions(user)).isZero();
    }

    @Test
    void aLoginThatVerifiedTheOldPasswordGetsNoSessionOnceThePasswordIsChanged() throws Exception {
        UUID user = seedUser("USER");
        Pause pause = new Pause();
        doAnswer(pause.afterRealCall()).when(passwordEncoder).matches(any(), any());

        Future<Object> login = pool.submit(() -> login(user, OLD_PASSWORD));
        pause.awaitReached();
        changePassword(user);
        pause.release();

        assertCode(login, "INVALID_CREDENTIALS");
        assertThat(liveSessions(user)).isZero();
    }

    @Test
    void aLoginRacingAnAdministratorsLockGetsNoSession() throws Exception {
        UUID admin = seedUser("ADMIN");
        UUID user = seedUser("USER");
        Pause pause = new Pause();
        doAnswer(pause.afterRealCall()).when(passwordEncoder).matches(any(), any());

        Future<Object> login = pool.submit(() -> login(user, OLD_PASSWORD));
        pause.awaitReached();
        lock(admin, user);
        pause.release();

        assertCode(login, "ACCOUNT_LOCKED");
        assertThat(liveSessions(user)).isZero();
    }

    @Test
    void aPasswordChangeDoesNotOverwriteAConcurrentLock() throws Exception {
        UUID admin = seedUser("ADMIN");
        UUID user = seedUser("USER");
        Pause pause = new Pause();
        // Pauses the password change after it has read the account and before it writes it.
        doAnswer(pause.afterRealCall()).when(passwordEncoder).encode(NEW_PASSWORD);

        Future<Object> change = pool.submit(run(() -> changePassword(user)));
        pause.awaitReached();
        Future<Object> locking = pool.submit(run(() -> lock(admin, user)));
        awaitBlockedOrDone(locking);
        pause.release();
        get(change);
        get(locking);

        assertThat(column(user, "status")).isEqualTo("LOCKED");
        assertThat(passwordEncoder.matches(NEW_PASSWORD, column(user, "password_hash"))).isTrue();
    }

    @Test
    void twoAdministratorsLockingAtOnceAreAuditedOnce() throws Exception {
        UUID firstAdmin = seedUser("ADMIN");
        UUID secondAdmin = seedUser("ADMIN");
        UUID user = seedUser("USER");

        Future<Object> first;
        Future<Object> second;
        try (Connection gate = gate("SELECT id FROM users WHERE id = ? FOR NO KEY UPDATE", user)) {
            first = pool.submit(run(() -> lock(firstAdmin, user)));
            second = pool.submit(run(() -> lock(secondAdmin, user)));
            await().atMost(TIMEOUT).until(() -> lockWaiters() >= 2);
            gate.commit();
        }
        get(first);
        get(second);

        assertThat(count("SELECT count(*) FROM audit_entries WHERE target_id = ? AND action = 'ACCOUNT_LOCKED'", user))
                .isEqualTo(1);
        assertThat(column(user, "auth_version")).isEqualTo("1");
    }

    @Test
    void aForgottenPasswordRequestRacingALockLeavesNoUsableResetToken() throws Exception {
        UUID user = seedUser("USER");

        Future<Object> request;
        try (Connection gate = gate("UPDATE users SET status = 'LOCKED' WHERE id = ?", user)) {
            request = pool.submit(run(() -> passwordResetService
                    .requestReset(new ForgotPasswordRequest(column(user, "email")))));
            awaitBlockedOrDone(request);
            gate.commit();
        }
        get(request);

        assertThat(usableResetTokens(user)).isZero();
    }

    // ------------------------------------------------------------------ reset tokens

    @Test
    void lockingAnAccountInvalidatesItsResetTokens() {
        UUID admin = seedUser("ADMIN");
        UUID user = seedUser("USER");
        seedResetToken(user, "first-" + user);

        lock(admin, user);

        assertThat(usableResetTokens(user)).isZero();
    }

    @Test
    void resettingThePasswordInvalidatesEveryOtherResetToken() {
        UUID user = seedUser("USER");
        seedResetToken(user, "first-" + user);
        seedResetToken(user, "second-" + user);

        passwordResetService.resetPassword(new ResetPasswordRequest("first-" + user, NEW_PASSWORD));

        assertThat(usableResetTokens(user)).isZero();
    }

    // ------------------------------------------------------------------ why a refresh token was revoked

    @Test
    void reusingALoggedOutTokenDoesNotEndTheOtherSessions() {
        UUID user = seedUser("USER");
        String loggedOut = login(user, OLD_PASSWORD);
        login(user, OLD_PASSWORD);
        logoutService.logout(new RefreshTokenRequest(loggedOut));

        assertInvalidRefreshToken(loggedOut);
        assertThat(liveSessions(user)).isEqualTo(1);
    }

    @Test
    void reusingATokenRevokedByAPasswordChangeDoesNotEndTheNewSession() {
        UUID user = seedUser("USER");
        String before = login(user, OLD_PASSWORD);
        changePassword(user);
        login(user, NEW_PASSWORD);

        assertInvalidRefreshToken(before);
        assertThat(liveSessions(user)).isEqualTo(1);
    }

    @Test
    void reusingARotatedTokenStillEndsEverySession() {
        UUID user = seedUser("USER");
        String rotated = login(user, OLD_PASSWORD);
        login(user, OLD_PASSWORD);
        refreshService.refresh(new RefreshTokenRequest(rotated));

        assertInvalidRefreshToken(rotated);
        assertThat(liveSessions(user)).isZero();
    }

    /** Rows revoked before V24 carry no reason, so they keep the strict rule. */
    @Test
    void reusingARevokedTokenWithoutAReasonStillEndsEverySession() {
        UUID user = seedUser("USER");
        String old = login(user, OLD_PASSWORD);
        jdbc.update("UPDATE refresh_tokens SET revoked_at = now() WHERE user_id = ?", user);
        login(user, OLD_PASSWORD);

        assertInvalidRefreshToken(old);
        assertThat(liveSessions(user)).isZero();
    }

    // ------------------------------------------------------------------ helpers

    private UUID seedUser(String role) {
        UUID id = UUID.randomUUID();
        String name = "c" + id.toString().replace("-", "").substring(0, 16);
        jdbc.update("INSERT INTO users (id, username, email, display_name, password_hash, platform_role) "
                + "VALUES (?, ?, ?, ?, ?, ?)", id, name, name + "@example.test", "Test " + name,
                passwordEncoder.encode(OLD_PASSWORD), role);
        users.add(id);
        return id;
    }

    /** @return the refresh token of the new session */
    private String login(UUID user, String password) {
        return loginService.login(new LoginRequest(column(user, "username"), password)).refreshToken();
    }

    private void changePassword(UUID user) {
        changePasswordService.changePassword(user, new ChangePasswordRequest(OLD_PASSWORD, NEW_PASSWORD));
    }

    private void lock(UUID admin, UUID user) {
        administration.changeStatus(admin, user, ChangeAccountStatusRequest.AccountStatus.LOCKED, "test");
    }

    private void seedResetToken(UUID user, String rawToken) {
        jdbc.update("INSERT INTO password_reset_tokens (id, user_id, token_hash, expires_at) "
                + "VALUES (?, ?, ?, now() + interval '30 minutes')", UUID.randomUUID(), user,
                RefreshTokenService.hash(rawToken));
    }

    private void assertInvalidRefreshToken(String rawToken) {
        assertThatThrownBy(() -> refreshService.refresh(new RefreshTokenRequest(rawToken)))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getCode()).isEqualTo("INVALID_REFRESH_TOKEN"));
    }

    private int liveSessions(UUID user) {
        return count("SELECT count(*) FROM refresh_tokens WHERE user_id = ? AND revoked_at IS NULL", user);
    }

    private int usableResetTokens(UUID user) {
        return count("SELECT count(*) FROM password_reset_tokens WHERE user_id = ? AND used_at IS NULL", user);
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private String column(UUID user, String column) {
        return jdbc.queryForObject("SELECT " + column + "::text FROM users WHERE id = ?", String.class, user);
    }

    /** Opens a transaction of the test's own that holds the row lock taken by {@code sql} until it commits. */
    private Connection gate(String sql, UUID user) throws SQLException {
        Connection connection = dataSource.getConnection();
        connection.setAutoCommit(false);
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, user);
            statement.execute();
        }
        return connection;
    }

    private int lockWaiters() {
        return count("SELECT count(*) FROM pg_stat_activity WHERE datname = current_database() "
                + "AND wait_event_type = 'Lock'");
    }

    /** Waits until the task either finished or is blocked by a database lock, so the race really overlaps. */
    private void awaitBlockedOrDone(Future<?> task) {
        await().atMost(TIMEOUT).until(() -> task.isDone() || lockWaiters() >= 1);
    }

    private static Callable<Object> run(Runnable action) {
        return Executors.callable(action);
    }

    private static Object get(Future<?> future) throws Exception {
        return future.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
    }

    private static void assertCode(Future<?> future, String code) {
        assertThatThrownBy(() -> get(future)).isInstanceOf(ExecutionException.class)
                .cause().isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo(code));
    }

    /** Stops the first call of a spied method after it has run, until the test releases it. */
    private static final class Pause {
        private final CountDownLatch reached = new CountDownLatch(1);
        private final CountDownLatch released = new CountDownLatch(1);
        private final AtomicBoolean first = new AtomicBoolean(true);

        Answer<Object> afterRealCall() {
            return invocation -> {
                Object result = invocation.callRealMethod();
                if (first.compareAndSet(true, false)) {
                    reached.countDown();
                    if (!released.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
                        throw new IllegalStateException("The test never released the paused call");
                    }
                }
                return result;
            };
        }

        void awaitReached() throws InterruptedException {
            assertThat(reached.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS)).as("paused call reached").isTrue();
        }

        void release() {
            released.countDown();
        }
    }
}
