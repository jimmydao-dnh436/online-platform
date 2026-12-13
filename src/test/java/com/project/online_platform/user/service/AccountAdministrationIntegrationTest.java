package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;

import com.project.online_platform.shared.contract.AccountAdministration;
import com.project.online_platform.shared.contract.UserAccountView;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.UserRepository;

/**
 * The administrator's search and lock against a real PostgreSQL, so the JPQL query itself is checked.
 * Skipped when no database is configured, like the other integration tests; CI sets DB_URL and runs it.
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class AccountAdministrationIntegrationTest {

    private static final Pageable FIRST_PAGE = PageRequest.of(0, 20);
    /** Any 64 hex characters, the length of the SHA-256 digest stored for a refresh token. */
    private static final String TOKEN_HASH = "a".repeat(64);

    @Autowired
    private AccountAdministration accounts;
    @Autowired
    private UserRepository users;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void emptyTheTables() {
        jdbc.execute("TRUNCATE refresh_tokens, users CASCADE");
    }

    @Test
    void searchMatchesUsernameEmailOrDisplayNameIgnoringCase() {
        UUID a = account("NguyenVanA", "van.a@example.com", "Nguyen Van A");
        UUID b = account("tranthib", "Thi.B@Example.com", "Tran Thi B");
        UUID c = account("lehoangc", "c@school.edu", "Le Hoang C");

        assertThat(ids(accounts.searchUsers("NGUYEN", null, FIRST_PAGE))).containsExactly(a);
        assertThat(ids(accounts.searchUsers("example.COM", null, FIRST_PAGE))).containsExactlyInAnyOrder(a, b);
        assertThat(ids(accounts.searchUsers("hoang c", null, FIRST_PAGE))).containsExactly(c);
    }

    // Needs a database created with a UTF-8 locale, like the PostgreSQL image used in CI.
    @Test
    void vietnameseLettersMatchIgnoringCase() {
        UUID a = account("nguyenvana", "a@example.com", "Nguyễn Văn A");
        UUID b = account("tranthib", "b@example.com", "TRẦN THỊ B");

        assertThat(ids(accounts.searchUsers("NGUYỄN", null, FIRST_PAGE))).containsExactly(a);
        assertThat(ids(accounts.searchUsers("trần thị", null, FIRST_PAGE))).containsExactly(b);
    }

    @Test
    void percentUnderscoreAndExclamationMarkAreCharactersToFind() {
        UUID underscore = account("learner_1", "u1@example.com", "Under Score");
        account("learnerx1", "x1@example.com", "Plain");
        UUID excited = account("excited", "e@example.com", "Hello!");

        // As LIKE wildcards, "_" would also match "learnerx1" and "%" would match everyone.
        assertThat(ids(accounts.searchUsers("r_1", null, FIRST_PAGE))).containsExactly(underscore);
        assertThat(accounts.searchUsers("%", null, FIRST_PAGE).getTotalElements()).isZero();
        assertThat(ids(accounts.searchUsers("o!", null, FIRST_PAGE))).containsExactly(excited);
    }

    @Test
    void newestFirstWithPaging() {
        UUID older = account("learner1", "l1@example.com", "Learner One");
        UUID newer = account("learner2", "l2@example.com", "Learner Two");
        UUID newest = account("learner3", "l3@example.com", "Learner Three");
        createdAt(older, "2026-01-01T00:00:00Z");
        createdAt(newer, "2026-02-01T00:00:00Z");
        createdAt(newest, "2026-03-01T00:00:00Z");

        Page<UserAccountView> first = accounts.searchUsers("learner", null, PageRequest.of(0, 2));
        assertThat(ids(first)).containsExactly(newest, newer);
        assertThat(first.getTotalElements()).isEqualTo(3);

        Page<UserAccountView> second = accounts.searchUsers("learner", null, PageRequest.of(1, 2));
        assertThat(ids(second)).containsExactly(older);
    }

    @Test
    void filtersByStatus() {
        UUID older = account("learner1", "l1@example.com", "Learner One");
        UUID locked = account("learner2", "l2@example.com", "Learner Two");
        UUID newest = account("learner3", "l3@example.com", "Learner Three");
        createdAt(older, "2026-01-01T00:00:00Z");
        createdAt(locked, "2026-02-01T00:00:00Z");
        createdAt(newest, "2026-03-01T00:00:00Z");
        jdbc.update("UPDATE users SET status = 'LOCKED' WHERE id = ?", locked);

        assertThat(ids(accounts.searchUsers("learner", "LOCKED", FIRST_PAGE))).containsExactly(locked);
        assertThat(ids(accounts.searchUsers(null, "ACTIVE", FIRST_PAGE))).containsExactly(newest, older);
    }

    @Test
    void softDeletedAccountsAreInvisible() {
        UUID gone = account("deleted1", "gone@example.com", "Gone");
        jdbc.update("UPDATE users SET deleted_at = now() WHERE id = ?", gone);

        assertThat(accounts.findUser(gone)).isEmpty();
        assertThat(accounts.searchUsers("deleted1", null, FIRST_PAGE).getTotalElements()).isZero();
    }

    @Test
    void lockingIsStoredAndRevokesTheRefreshTokens() {
        UUID id = account("learner9", "l9@example.com", "Learner Nine");
        jdbc.update("INSERT INTO refresh_tokens (user_id, token_hash, expires_at) "
                + "VALUES (?, ?, now() + interval '7 days')", id, TOKEN_HASH);

        assertThat(accounts.changeStatus(id, "LOCKED").status()).isEqualTo("LOCKED");
        assertThat(statusInDatabase(id)).isEqualTo("LOCKED");
        assertThat(activeTokens(id)).isZero();

        // Unlocking does not bring the tokens back: the user logs in again.
        assertThat(accounts.changeStatus(id, "ACTIVE").status()).isEqualTo("ACTIVE");
        assertThat(statusInDatabase(id)).isEqualTo("ACTIVE");
        assertThat(activeTokens(id)).isZero();
    }

    private UUID account(String username, String email, String displayName) {
        UserEntity user = new UserEntity();
        user.setUsername(username);
        user.setEmail(email);
        user.setDisplayName(displayName);
        user.setPasswordHash("$2a$10$not-a-real-hash");
        return users.saveAndFlush(user).getId();
    }

    private void createdAt(UUID id, String instant) {
        jdbc.update("UPDATE users SET created_at = ?::timestamptz WHERE id = ?", instant, id);
    }

    private String statusInDatabase(UUID id) {
        return jdbc.queryForObject("SELECT status FROM users WHERE id = ?", String.class, id);
    }

    private Integer activeTokens(UUID id) {
        return jdbc.queryForObject("SELECT count(*) FROM refresh_tokens WHERE user_id = ? AND revoked_at IS NULL",
                Integer.class, id);
    }

    private static List<UUID> ids(Page<UserAccountView> page) {
        return page.getContent().stream().map(UserAccountView::id).toList();
    }
}
