package com.project.online_platform.interaction.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.modulith.events.IncompleteEventPublications;

/** The two periodic registry jobs delegate with the configured ages and never let a failure stop the schedule. */
class EventPublicationMaintenanceTest {

    private final IncompleteEventPublications incomplete = mock(IncompleteEventPublications.class);
    private final CompletedEventPublications completed = mock(CompletedEventPublications.class);
    private final EventPublicationMaintenance job = new EventPublicationMaintenance(incomplete, completed,
            Duration.ofMinutes(5), Duration.ofDays(7));

    @Test
    void incompletePublicationsOlderThanTheConfiguredAgeAreResubmitted() {
        job.resubmitIncomplete();

        verify(incomplete).resubmitIncompletePublicationsOlderThan(Duration.ofMinutes(5));
    }

    @Test
    void completedPublicationsOlderThanTheRetentionArePurged() {
        job.purgeCompleted();

        verify(completed).deletePublicationsOlderThan(Duration.ofDays(7));
    }

    @Test
    void aFailingRunIsSwallowedSoTheNextScheduledRunStillHappens() {
        doThrow(new IllegalStateException("registry down")).when(incomplete)
                .resubmitIncompletePublicationsOlderThan(Duration.ofMinutes(5));
        doThrow(new IllegalStateException("registry down")).when(completed)
                .deletePublicationsOlderThan(Duration.ofDays(7));

        assertThatCode(job::resubmitIncomplete).doesNotThrowAnyException();
        assertThatCode(job::purgeCompleted).doesNotThrowAnyException();
    }

    @Test
    void aZeroOrNegativeAgeIsRefusedAtStartupBecauseItWouldRedeliverEventsInFlight() {
        assertThatThrownBy(() -> new EventPublicationMaintenance(incomplete, completed, Duration.ZERO,
                Duration.ofDays(7))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EventPublicationMaintenance(incomplete, completed, Duration.ofMinutes(5),
                Duration.ofDays(-1))).isInstanceOf(IllegalArgumentException.class);
        assertThat(job).isNotNull();
    }
}
