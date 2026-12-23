package com.project.online_platform.interaction.config;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.modulith.events.IncompleteEventPublications;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodic upkeep of the Spring Modulith event registry (table {@code event_publication}).
 * <ul>
 *   <li><b>Resubmit</b>: a publication whose listener crashed or failed stays incomplete. The restart-time republish
 *       (application.yaml) only helps when the application restarts, so this job delivers such events again while
 *       the application keeps running. Only publications older than {@code app.events.resubmit-older-than} (default
 *       5 minutes) are taken, so an event that a listener is still processing is left alone.</li>
 *   <li><b>Purge</b>: completed publications are deleted after {@code app.events.completed-retention} (default 7 days),
 *       otherwise the table grows by one row per event and listener for ever.</li>
 * </ul>
 * Redelivery is at-least-once, so listeners must be idempotent. InteractionEventListener is: it stores a
 * deduplication key and inserts with ON CONFLICT DO NOTHING. AuditEventListener is not, so a redelivered audit event
 * adds a second audit row.
 * <p>
 * Settings: {@code app.events.maintenance-enabled} (default true) switches both jobs off;
 * {@code app.events.resubmit-ms} (5 min) and {@code app.events.purge-ms} (1 hour) are the delays between runs.
 * Go equivalent: two ticker goroutines, one re-enqueueing stuck jobs and one deleting finished ones.
 */
@Component
@ConditionalOnProperty(name = "app.events.maintenance-enabled", havingValue = "true", matchIfMissing = true)
public class EventPublicationMaintenance {

    private static final Logger log = LoggerFactory.getLogger(EventPublicationMaintenance.class);

    private final IncompleteEventPublications incomplete;
    private final CompletedEventPublications completed;
    private final Duration resubmitOlderThan;
    private final Duration completedRetention;

    public EventPublicationMaintenance(IncompleteEventPublications incomplete, CompletedEventPublications completed,
            @Value("${app.events.resubmit-older-than:5m}") Duration resubmitOlderThan,
            @Value("${app.events.completed-retention:7d}") Duration completedRetention) {
        if (resubmitOlderThan.isNegative() || resubmitOlderThan.isZero()) {
            // Zero would redeliver events that are being processed right now.
            throw new IllegalArgumentException("app.events.resubmit-older-than must be positive");
        }
        if (completedRetention.isNegative() || completedRetention.isZero()) {
            throw new IllegalArgumentException("app.events.completed-retention must be positive");
        }
        this.incomplete = incomplete;
        this.completed = completed;
        this.resubmitOlderThan = resubmitOlderThan;
        this.completedRetention = completedRetention;
    }

    /** The initial delay keeps the first run away from start-up, where the registry republishes on its own. */
    @Scheduled(fixedDelayString = "${app.events.resubmit-ms:300000}",
            initialDelayString = "${app.events.resubmit-initial-delay-ms:300000}")
    public void resubmitIncomplete() {
        try {
            incomplete.resubmitIncompletePublicationsOlderThan(resubmitOlderThan);
        } catch (RuntimeException e) {
            // A failed run must not cancel the schedule; the next run tries again.
            log.warn("Resubmitting incomplete event publications failed and will be retried", e);
        }
    }

    @Scheduled(fixedDelayString = "${app.events.purge-ms:3600000}",
            initialDelayString = "${app.events.purge-initial-delay-ms:600000}")
    public void purgeCompleted() {
        try {
            completed.deletePublicationsOlderThan(completedRetention);
        } catch (RuntimeException e) {
            log.warn("Purging completed event publications failed and will be retried", e);
        }
    }
}
