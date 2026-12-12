package com.project.online_platform.learning.service;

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
 * The receipt cleanup statement on a real PostgreSQL: which rows go, which stay, that bounded batches still reach
 * every old row, and that V20's index exists. Seeded rows belong to one throw-away user and are removed afterwards.
 * <p>
 * The public job method is called with the real clock and the default retention (90 days); the batch behaviour is
 * checked through the package-visible {@code purge}, which is why this test lives in the service package.
 */
class SyncOperationCleanupPostgresTest extends PostgresIntegrationTest {

    private static final Instant NOW = Instant.now();

    @Autowired
    private SyncOperationCleanupService cleanup;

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
        jdbc.update("DELETE FROM sync_operations WHERE user_id = ?", user);
        jdbc.update("DELETE FROM users WHERE id = ?", user);
    }

    private UUID receipt(Duration age) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO sync_operations (operation_id, user_id, type, result, processed_at) "
                + "VALUES (?, ?, 'COMPLETE_LESSON', 'APPLIED', ?)", id, user, Timestamp.from(NOW.minus(age)));
        return id;
    }

    private int rows() {
        return jdbc.queryForObject("SELECT count(*) FROM sync_operations WHERE user_id = ?", Integer.class, user);
    }

    @Test
    void theScheduledRunRemovesReceiptsOlderThanNinetyDaysAndKeepsTheRest() {
        UUID old = receipt(Duration.ofDays(120));
        UUID justInside = receipt(Duration.ofDays(89));
        UUID recent = receipt(Duration.ofDays(1));

        cleanup.purgeOldReceipts();

        assertThat(jdbc.queryForList("SELECT operation_id FROM sync_operations WHERE user_id = ?", UUID.class, user))
                .containsExactlyInAnyOrder(justInside, recent)
                .doesNotContain(old);
    }

    @Test
    void aSmallBatchSizeStillRemovesEveryOldReceiptAndNoOtherRow() {
        for (int i = 0; i < 5; i++) {
            receipt(Duration.ofDays(200 + i));
        }
        receipt(Duration.ofDays(2));

        int removed = cleanup.purge(NOW.minus(Duration.ofDays(90)), 2);

        assertThat(removed).isEqualTo(5);
        assertThat(rows()).isEqualTo(1);
    }

    @Test
    void anExactMultipleOfTheBatchSizeEndsWithAnEmptyBatchAndNothingIsLeft() {
        for (int i = 0; i < 4; i++) {
            receipt(Duration.ofDays(150));
        }

        assertThat(cleanup.purge(NOW.minus(Duration.ofDays(90)), 2)).isEqualTo(4);
        assertThat(rows()).isZero();
    }

    @Test
    void theProcessedAtIndexOfV20Exists() {
        Integer found = jdbc.queryForObject("SELECT count(*) FROM pg_indexes WHERE tablename = 'sync_operations' "
                + "AND indexname = 'idx_sync_operations_processed_at'", Integer.class);

        assertThat(found).isEqualTo(1);
    }
}
