package com.project.online_platform.interaction.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.project.online_platform.admin.AdminEvents;
import com.project.online_platform.learning.LearningEvents;
import com.project.online_platform.support.PostgresIntegrationTest;

/**
 * Spring Modulith delivers an {@code @ApplicationModuleListener} event at least once: when the listener committed but
 * the publication could not be marked completed (crash, lost connection), the event is delivered again on restart or
 * resubmission. A replay is the same event object reaching the listener again, which is what these tests do, on a real
 * PostgreSQL so the stored rows are what is asserted.
 * <p>
 * The same event must not produce a second notification, while a genuinely new event (for example a course hidden a
 * second time after being restored) must.
 */
@TestPropertySource(properties = "app.interaction.deadline-initial-delay-ms=86400000")
class InteractionEventListenerPostgresTest extends PostgresIntegrationTest {

    private static final Instant AT = Instant.parse("2026-11-01T08:00:00Z");

    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    @Autowired
    private ApplicationEventPublisher events;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private InteractionTestData data;
    private UUID user;

    @BeforeEach
    void seed() {
        data = new InteractionTestData(jdbc);
        data.cleanUp();
        user = data.user();
    }

    @AfterEach
    void cleanUp() {
        data.cleanUp();
        jdbc.update("DELETE FROM event_publication WHERE listener_id LIKE ?",
                InteractionEventListener.class.getName() + "%");
    }

    /**
     * Publishes the event the way the owning module does (inside a transaction) and waits until every publication
     * addressed to the Interaction listener has completed, so the assertions never race the async listener.
     * Publishing an equal event again is a replay: the listener sees the same payload a second time.
     */
    private void publish(Object event) {
        int before = completedPublications();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> events.publishEvent(event));
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(completedPublications()).isEqualTo(before + 1));
    }

    private int completedPublications() {
        return jdbc.queryForObject("SELECT count(*) FROM event_publication WHERE completion_date IS NOT NULL "
                + "AND listener_id LIKE ?", Integer.class, InteractionEventListener.class.getName() + "%");
    }

    private int notifications(String type) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ? AND type = ?",
                Integer.class, user, type);
    }

    @Test
    void replayedCourseCompletedNotifiesOnce() {
        var event = new LearningEvents.CourseCompleted(UUID.randomUUID(), user, UUID.randomUUID(), AT);

        publish(event);
        publish(event);

        assertThat(notifications("COURSE_COMPLETED")).isEqualTo(1);
    }

    @Test
    void replayedCourseHiddenNotifiesOnceButASecondHidingNotifiesAgain() {
        UUID course = UUID.randomUUID();
        var hidden = new AdminEvents.CourseHiddenByAdmin(course, user, UUID.randomUUID(), "spam", AT);
        var hiddenAgainLater = new AdminEvents.CourseHiddenByAdmin(course, user, hidden.adminId(), "spam",
                AT.plus(Duration.ofDays(3)));

        publish(hidden);
        publish(hidden);
        assertThat(notifications("COURSE_HIDDEN")).isEqualTo(1);

        publish(hiddenAgainLater);
        assertThat(notifications("COURSE_HIDDEN")).isEqualTo(2);
    }

    @Test
    void replayedAccountStatusChangeNotifiesOnceButLockingTwiceNotifiesTwice() {
        UUID admin = UUID.randomUUID();
        var locked = new AdminEvents.AccountStatusChanged(user, "LOCKED", admin, null, AT);
        var unlocked = new AdminEvents.AccountStatusChanged(user, "ACTIVE", admin, null, AT.plusSeconds(60));
        var lockedAgain = new AdminEvents.AccountStatusChanged(user, "LOCKED", admin, null, AT.plusSeconds(120));

        publish(locked);
        publish(locked);
        publish(unlocked);
        publish(lockedAgain);

        assertThat(notifications("ACCOUNT_STATUS")).isEqualTo(3);
    }
}
