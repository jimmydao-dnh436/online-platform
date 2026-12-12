package com.project.online_platform.user.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.function.IntSupplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.project.online_platform.user.repository.PasswordResetTokenRepository;
import com.project.online_platform.user.repository.RefreshTokenRepository;

/**
 * Removes refresh tokens and password-reset tokens that can never be used again, so the two tables do not grow
 * for ever. A token is removed {@value #RETENTION_DAYS} days after it expired or was revoked/used: long enough to keep
 * recent rows for reuse detection and support questions, since a refresh token only lives seven days.
 * <p>
 * Each delete statement removes at most {@value #BATCH_SIZE} rows in its own short transaction, so a large backlog
 * never holds one long lock and a failure keeps the batches already committed. Go equivalent: a ticker goroutine that
 * runs {@code DELETE ... LIMIT n} in a loop.
 */
@Service
public class TokenCleanupService {

    static final int RETENTION_DAYS = 30;
    static final int BATCH_SIZE = 1000;
    private static final Logger log = LoggerFactory.getLogger(TokenCleanupService.class);

    private final RefreshTokenRepository refreshTokens;
    private final PasswordResetTokenRepository resetTokens;
    private final TransactionTemplate tx;
    private final Clock clock;

    public TokenCleanupService(RefreshTokenRepository refreshTokens, PasswordResetTokenRepository resetTokens,
                               PlatformTransactionManager transactionManager, Clock clock) {
        this.refreshTokens = refreshTokens;
        this.resetTokens = resetTokens;
        // The class is not @Transactional: every batch must commit on its own, which a template makes explicit.
        this.tx = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /** The initial delay keeps the first run away from application start-up (and from tests). */
    @Scheduled(fixedDelayString = "${app.auth.token-cleanup-ms:21600000}",
            initialDelayString = "${app.auth.token-cleanup-initial-delay-ms:600000}")
    public void purgeStaleTokens() {
        try {
            Instant cutoff = clock.instant().minus(Duration.ofDays(RETENTION_DAYS));
            int removed = purge(cutoff, BATCH_SIZE);
            if (removed > 0) {
                log.info("Removed {} stale authentication tokens", removed);
            }
        } catch (RuntimeException e) {
            // A failed run must not cancel the schedule: the next run retries from the committed state.
            log.warn("Token cleanup failed and will be retried at the next run", e);
        }
    }

    /** @return the number of rows removed from both tables */
    int purge(Instant cutoff, int batchSize) {
        return deleteInBatches(() -> refreshTokens.deleteStaleBatch(cutoff, batchSize), batchSize)
                + deleteInBatches(() -> resetTokens.deleteStaleBatch(cutoff, batchSize), batchSize);
    }

    private int deleteInBatches(IntSupplier deleteOneBatch, int batchSize) {
        int total = 0;
        int deleted;
        do {
            Integer result = tx.execute(status -> deleteOneBatch.getAsInt());
            deleted = result == null ? 0 : result;
            total += deleted;
        } while (deleted >= batchSize);
        return total;
    }
}
