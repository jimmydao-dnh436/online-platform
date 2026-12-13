package com.project.online_platform.interaction.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.project.online_platform.support.PostgresIntegrationTest;

/**
 * The purge against the real Modulith registry table: only completed publications older than the retention go; recent
 * completed ones and incomplete ones (even very old) stay, because an incomplete event still has to be delivered.
 */
class EventPublicationMaintenancePostgresTest extends PostgresIntegrationTest {

    private static final String EVENT_TYPE = "test.EventPublicationMaintenanceProbe";

    @Autowired
    private EventPublicationMaintenance job;

    @AfterEach
    void removeProbeRows() {
        jdbc.update("DELETE FROM event_publication WHERE event_type = ?", EVENT_TYPE);
    }

    private UUID publication(Duration publishedAgo, Duration completedAgo) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("INSERT INTO event_publication (id, listener_id, event_type, serialized_event, publication_date, "
                + "completion_date, status) VALUES (?, 'probe.Listener.on', ?, '{}', ?, ?, ?)", id, EVENT_TYPE,
                Timestamp.from(now.minus(publishedAgo)),
                completedAgo == null ? null : Timestamp.from(now.minus(completedAgo)),
                completedAgo == null ? "PUBLISHED" : "COMPLETED");
        return id;
    }

    private boolean exists(UUID id) {
        return jdbc.queryForObject("SELECT count(*) FROM event_publication WHERE id = ?", Integer.class, id) == 1;
    }

    @Test
    void onlyCompletedPublicationsOlderThanSevenDaysArePurged() {
        UUID oldCompleted = publication(Duration.ofDays(20), Duration.ofDays(10));
        UUID recentCompleted = publication(Duration.ofDays(2), Duration.ofDays(1));
        UUID oldIncomplete = publication(Duration.ofDays(30), null);

        job.purgeCompleted();

        assertThat(exists(oldCompleted)).isFalse();
        assertThat(exists(recentCompleted)).isTrue();
        assertThat(exists(oldIncomplete)).isTrue();
    }
}
