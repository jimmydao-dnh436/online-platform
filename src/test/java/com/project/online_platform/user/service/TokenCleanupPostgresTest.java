package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.project.online_platform.support.PostgresIntegrationTest;

/**
 * The cleanup statements on a real PostgreSQL: which rows go, which stay, and that the bounded batches still reach
 * every stale row. The seeded rows belong to one throw-away user and are removed afterwards.
 */
class TokenCleanupPostgresTest extends PostgresIntegrationTest {

    private static final Instant NOW = Instant.now();
    private static final Instant CUTOFF = NOW.minus(Duration.ofDays(30));

    @Autowired
    private TokenCleanupService cleanup;

    private UUID user;

    @BeforeEach
    void seedUser() {
        user = UUID.randomUUID();
        String token = user.toString().replace("-", "").substring(0, 16);
        jdbc.update("INSERT INTO users (id, username, email, display_name, password_hash) VALUES (?, ?, ?, ?, ?)",
                user, "u" + token, "u" + token + "@example.test", "Test " + token, "not-a-real-hash");
    }

    @AfterEach
    void removeRows() {
        jdbc.update("DELETE FROM refresh_tokens WHERE user_id = ?", user);
        jdbc.update("DELETE FROM password_reset_tokens WHERE user_id = ?", user);
        jdbc.update("DELETE FROM users WHERE id = ?", user);
    }

    private static Timestamp ago(Duration age) {
        return Timestamp.from(NOW.minus(age));
    }

    private void refreshToken(String label, Duration expiredAgo, Duration revokedAgo) {
        // expiredAgo negative means "expires in the future".
        jdbc.update("INSERT INTO refresh_tokens (user_id, token_hash, expires_at, revoked_at) VALUES (?, ?, ?, ?)",
                user, label + UUID.randomUUID().toString().replace("-", "").substring(0, 8),
                Timestamp.from(NOW.minus(expiredAgo)), revokedAgo == null ? null : ago(revokedAgo));
    }

    private void resetToken(String label, Duration expiredAgo, Duration usedAgo) {
        jdbc.update("INSERT INTO password_reset_tokens (id, user_id, token_hash, expires_at, used_at) "
                + "VALUES (?, ?, ?, ?, ?)", UUID.randomUUID(), user,
                label + UUID.randomUUID().toString().replace("-", "").substring(0, 8),
                Timestamp.from(NOW.minus(expiredAgo)), usedAgo == null ? null : ago(usedAgo));
    }

    private int refreshRows() {
        return jdbc.queryForObject("SELECT count(*) FROM refresh_tokens WHERE user_id = ?", Integer.class, user);
    }

    private int resetRows() {
        return jdbc.queryForObject("SELECT count(*) FROM password_reset_tokens WHERE user_id = ?", Integer.class, user);
    }

    @Test
    void removesOnlyTokensExpiredOrSpentMoreThanThirtyDaysAgo() {
        refreshToken("old-expired", Duration.ofDays(40), null);          // removed
        refreshToken("old-revoked", Duration.ofDays(35), Duration.ofDays(42)); // removed
        refreshToken("recent-expired", Duration.ofDays(5), null);        // kept: inside the retention window
        refreshToken("recent-revoked", Duration.ofDays(1), Duration.ofDays(2)); // kept
        refreshToken("active", Duration.ofDays(-7), null);               // kept: still usable
        resetToken("old-expired", Duration.ofDays(40), null);            // removed
        resetToken("old-used", Duration.ofDays(35), Duration.ofDays(36)); // removed
        resetToken("recent-used", Duration.ofDays(1), Duration.ofDays(1)); // kept
        resetToken("active", Duration.ofMinutes(-30), null);             // kept

        cleanup.purge(CUTOFF, 1000);

        assertThat(refreshRows()).isEqualTo(3);
        assertThat(resetRows()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_tokens WHERE user_id = ? "
                + "AND token_hash LIKE 'active%'", Integer.class, user)).isEqualTo(1);
    }

    @Test
    void aBacklogLargerThanOneBatchIsRemovedByRepeatingTheBatch() {
        for (int i = 0; i < 7; i++) {
            refreshToken("old", Duration.ofDays(60), Duration.ofDays(61));
            resetToken("old", Duration.ofDays(60), null);
        }
        refreshToken("active", Duration.ofDays(-7), null);

        int removed = cleanup.purge(CUTOFF, 3);

        assertThat(removed).isEqualTo(14);
        assertThat(refreshRows()).isEqualTo(1);
        assertThat(resetRows()).isZero();
    }

    @Test
    void aRunWithNothingStaleChangesNothing() {
        refreshToken("active", Duration.ofDays(-7), null);

        assertThat(cleanup.purge(CUTOFF, 1000)).isZero();
        assertThat(refreshRows()).isEqualTo(1);
    }
}
