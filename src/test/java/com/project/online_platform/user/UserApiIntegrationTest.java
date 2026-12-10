package com.project.online_platform.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.project.online_platform.support.PostgresIntegrationTest;

/**
 * {@link UserApi} against a real PostgreSQL, so the JPQL query, the status filter and the soft-delete restriction
 * are checked end to end. Rows are inserted with plain SQL and removed in {@link #deleteOwnRows()}; other tests'
 * rows are left alone.
 */
class UserApiIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private UserApi userApi;

    private final List<UUID> created = new ArrayList<>();

    @AfterEach
    void deleteOwnRows() {
        for (UUID id : created) {
            jdbc.update("DELETE FROM users WHERE id = ?", id);
        }
        created.clear();
    }

    @Test
    void activeAccountIsActive() {
        UUID id = insertUser("ACTIVE", false);

        assertThat(userApi.isActive(id)).isTrue();
        assertThat(userApi.activeUserIds(List.of(id))).containsExactly(id);
    }

    @Test
    void lockedAccountIsNotActive() {
        UUID id = insertUser("LOCKED", false);

        assertThat(userApi.isActive(id)).isFalse();
        assertThat(userApi.activeUserIds(List.of(id))).isEmpty();
    }

    @Test
    void softDeletedAccountIsNotActiveEvenWhenItsStatusIsActive() {
        UUID id = insertUser("ACTIVE", true);

        assertThat(userApi.isActive(id)).isFalse();
        assertThat(userApi.activeUserIds(List.of(id))).isEmpty();
    }

    @Test
    void unknownIdIsNotActive() {
        UUID unknown = UUID.randomUUID();

        assertThat(userApi.isActive(unknown)).isFalse();
        assertThat(userApi.activeUserIds(List.of(unknown))).isEmpty();
    }

    @Test
    void emptyAndNullInputGiveAnEmptySet() {
        assertThat(userApi.activeUserIds(List.of())).isEmpty();
        assertThat(userApi.activeUserIds(null)).isEmpty();
        assertThat(userApi.isActive(null)).isFalse();
    }

    @Test
    void mixedListKeepsOnlyTheActiveLiveAccounts() {
        UUID active1 = insertUser("ACTIVE", false);
        UUID active2 = insertUser("ACTIVE", false);
        UUID locked = insertUser("LOCKED", false);
        UUID deleted = insertUser("ACTIVE", true);
        UUID unknown = UUID.randomUUID();

        assertThat(userApi.activeUserIds(List.of(active1, locked, deleted, unknown, active2, active1)))
                .containsExactlyInAnyOrder(active1, active2);
    }

    @Test
    void listLongerThanOneChunkIsStillAnsweredCompletely() {
        // 1005 ids force a second query (chunk size 1000); the active accounts sit in both chunks.
        List<UUID> ids = new ArrayList<>(IntStream.range(0, 1003).mapToObj(i -> UUID.randomUUID()).toList());
        UUID inFirstChunk = insertUser("ACTIVE", false);
        UUID inSecondChunk = insertUser("ACTIVE", false);
        ids.add(0, inFirstChunk);
        ids.add(inSecondChunk);

        assertThat(userApi.activeUserIds(ids)).containsExactlyInAnyOrder(inFirstChunk, inSecondChunk);
    }

    /** Inserts one account with unique credentials and remembers its id for clean-up. */
    private UUID insertUser(String status, boolean softDeleted) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO users (id, username, email, display_name, password_hash, status, deleted_at)
                VALUES (?, ?, ?, ?, ?, ?, CASE WHEN ? THEN now() ELSE NULL END)
                """,
                id, "uapi_" + suffix, "uapi_" + suffix + "@example.test", "User Api Test",
                "$2a$10$not-a-real-hash", status, softDeleted);
        created.add(id);
        return id;
    }
}
