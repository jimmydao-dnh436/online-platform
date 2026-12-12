package com.project.online_platform.learning.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.project.online_platform.learning.repository.SyncOperationRepository;

/**
 * Removes offline-sync receipts older than {@code app.learning.sync-retention-days} (default 90), so
 * {@code sync_operations} does not grow for ever. A receipt only has to outlive the time a device can still hold an
 * unsent operation and resend it (FR-OFF-12); after that nothing can replay its id.
 * <p>
 * Each DELETE removes at most {@value #BATCH_SIZE} rows in its own short transaction, so a large backlog never holds
 * one long lock and a failure keeps the batches already committed. Same style as the User module's token cleanup.
 * <p>
 * Settings: {@code app.learning.sync-cleanup-enabled} (default true) switches the job off,
 * {@code app.learning.sync-cleanup-ms} is the delay between runs (default 6 hours). Scheduling itself is enabled
 * application-wide by the {@code @EnableScheduling} of the other modules' configuration.
 */
@Service
@ConditionalOnProperty(name = "app.learning.sync-cleanup-enabled", havingValue = "true", matchIfMissing = true)
public class SyncOperationCleanupService {

    static final int BATCH_SIZE = 1000;
    private static final Logger log = LoggerFactory.getLogger(SyncOperationCleanupService.class);

    private final SyncOperationRepository receipts;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final int retentionDays;

    public SyncOperationCleanupService(SyncOperationRepository receipts, PlatformTransactionManager transactionManager,
            Clock clock, @Value("${app.learning.sync-retention-days:90}") int retentionDays) {
        if (retentionDays < 1) {
            // Zero or negative would delete receipts that a device may still resend: refuse to start instead.
            throw new IllegalArgumentException("app.learning.sync-retention-days must be at least 1");
        }
        this.receipts = receipts;
        // The class is not @Transactional: every batch must commit on its own, which a template makes explicit.
        this.tx = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.retentionDays = retentionDays;
    }

    /** The initial delay keeps the first run away from application start-up (and from tests). */
    @Scheduled(fixedDelayString = "${app.learning.sync-cleanup-ms:21600000}",
            initialDelayString = "${app.learning.sync-cleanup-initial-delay-ms:600000}")
    public void purgeOldReceipts() {
        try {
            int removed = purge(clock.instant().minus(Duration.ofDays(retentionDays)), BATCH_SIZE);
            if (removed > 0) {
                log.info("Removed {} offline sync receipts older than {} days", removed, retentionDays);
            }
        } catch (RuntimeException e) {
            // A failed run must not cancel the schedule: the next run retries from the committed state.
            log.warn("Sync receipt cleanup failed and will be retried at the next run", e);
        }
    }

    /** @return the number of receipts removed */
    int purge(Instant cutoff, int batchSize) {
        int total = 0;
        int deleted;
        do {
            Integer result = tx.execute(status -> receipts.deleteProcessedBefore(cutoff, batchSize));
            deleted = result == null ? 0 : result;
            total += deleted;
        } while (deleted >= batchSize);
        return total;
    }
}
