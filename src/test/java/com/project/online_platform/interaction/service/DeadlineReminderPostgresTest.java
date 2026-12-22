package com.project.online_platform.interaction.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.project.online_platform.interaction.repository.DeadlineReminderClaims;
import com.project.online_platform.interaction.repository.DeadlineReminderClaims.ClaimedReminder;
import com.project.online_platform.support.ConcurrentRunner;
import com.project.online_platform.support.ConcurrentRunner.Outcome;
import com.project.online_platform.support.PostgresIntegrationTest;

/**
 * The deadline-reminder job against a real PostgreSQL: the claim ({@code FOR UPDATE SKIP LOCKED}), the per-reminder
 * transaction, and the unique index on DEADLINE_REMINDER notifications cannot be proven with mocks.
 * <p>
 * The hourly {@code @Scheduled} trigger is pushed a day away so it cannot run during a test; every scan here is
 * started by the test itself. Only {@link EnrolmentRecipients} is replaced (it reads another module), so the
 * recipient lists are chosen by the test; everything else is the real code on the real schema.
 */
@TestPropertySource(properties = "app.interaction.deadline-initial-delay-ms=86400000")
class DeadlineReminderPostgresTest extends PostgresIntegrationTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    @Autowired
    private DeadlineReminderService service;
    @Autowired
    private DeadlineReminderClaims claims;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @MockitoBean
    private EnrolmentRecipients recipients;

    private InteractionTestData data;
    private UUID instructor;

    @BeforeEach
    void seedInstructor() {
        data = new InteractionTestData(jdbc);
        data.cleanUp();
        instructor = data.user();
    }

    @AfterEach
    void cleanUp() {
        data.cleanUp();
    }

    private Instant inHours(long hours) {
        return Instant.now().plus(Duration.ofHours(hours));
    }

    private int notificationCount(UUID reminderId) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE type = 'DEADLINE_REMINDER' "
                + "AND reference_id = ?", Integer.class, reminderId);
    }

    private boolean isReminded(UUID reminderId) {
        return jdbc.queryForObject("SELECT reminded_at IS NOT NULL FROM deadline_reminders WHERE id = ?",
                Boolean.class, reminderId);
    }

    @Test
    void overlappingScansNotifyEachLearnerExactlyOnce() {
        UUID course = data.course(instructor);
        List<UUID> learners = data.users(3);
        when(recipients.ofCourse(any())).thenReturn(learners);
        List<UUID> reminderIds = List.of(
                data.reminder(course, instructor, "A", inHours(2)),
                data.reminder(course, instructor, "B", inHours(3)),
                data.reminder(course, instructor, "C", inHours(4)));

        List<Outcome<Integer>> outcomes = ConcurrentRunner.repeat(4, service::scan, TIMEOUT);

        assertThat(outcomes).allSatisfy(outcome -> assertThat(outcome.succeeded())
                .as("scan result: %s", outcome.error()).isTrue());
        // Three reminders, each delivered by exactly one of the four scans.
        assertThat(outcomes.stream().mapToInt(Outcome::value).sum()).isEqualTo(3);
        // What was stored: one notification per (learner, reminder), nothing twice.
        for (UUID reminderId : reminderIds) {
            assertThat(notificationCount(reminderId)).isEqualTo(3);
            assertThat(isReminded(reminderId)).isTrue();
        }
        assertThat(jdbc.queryForObject("SELECT count(DISTINCT (user_id, reference_id)) FROM notifications "
                + "WHERE type = 'DEADLINE_REMINDER'", Integer.class)).isEqualTo(9);
    }

    @Test
    void claimSkipsRowsThatAnOpenClaimHasLocked() throws Exception {
        UUID course = data.course(instructor);
        for (int i = 0; i < 3; i++) {
            data.reminder(course, instructor, "R" + i, inHours(2 + i));
        }
        Instant now = Instant.now();
        Instant until = now.plus(Duration.ofHours(24));
        Instant staleBefore = now.minus(Duration.ofMinutes(15));
        TransactionTemplate first = new TransactionTemplate(transactionManager);
        TransactionTemplate second = new TransactionTemplate(transactionManager);
        second.setPropagationBehavior(TransactionTemplate.PROPAGATION_REQUIRES_NEW);

        List<ClaimedReminder> concurrentClaim = first.execute(status -> {
            // Claim two rows and keep this transaction open, so both rows stay locked.
            List<ClaimedReminder> held = claims.claimDue(now, until, staleBefore, 2);
            assertThat(held).hasSize(2);
            // A second transaction on another thread asks for everything. It must not wait for the locked rows
            // (the timeout would fail the test) and must receive only the one row nobody holds.
            List<ClaimedReminder> other = CompletableFuture.supplyAsync(() ->
                    second.execute(s -> claims.claimDue(now, until, staleBefore, 10)))
                    .orTimeout(TIMEOUT.toSeconds(), TimeUnit.SECONDS).join();
            assertThat(other).hasSize(1);
            assertThat(other).extracting(ClaimedReminder::id)
                    .doesNotContainAnyElementsOf(held.stream().map(ClaimedReminder::id).toList());
            return other;
        });

        assertThat(concurrentClaim).hasSize(1);
        // After both commits all three rows carry a claim and none is claimable again.
        List<ClaimedReminder> leftover = first.execute(status -> claims.claimDue(now, until, staleBefore, 10));
        assertThat(leftover).isEmpty();
    }

    @Test
    void aFailingReminderIsRolledBackAloneAndRetriedAfterItsClaimGoesStale() {
        UUID goodCourse = data.course(instructor);
        UUID badCourse = data.course(instructor);
        UUID before = data.reminder(goodCourse, instructor, "Before", inHours(2));
        UUID broken = data.reminder(badCourse, instructor, "Broken", inHours(3));
        UUID after = data.reminder(goodCourse, instructor, "After", inHours(4));
        List<UUID> learners = data.users(2);
        UUID missingUser = UUID.randomUUID();
        when(recipients.ofCourse(goodCourse)).thenReturn(learners);
        // First recipient is valid and the second violates the users foreign key: the batch insert fails half way.
        when(recipients.ofCourse(badCourse)).thenReturn(List.of(learners.get(0), missingUser));

        int delivered = service.scan();

        assertThat(delivered).isEqualTo(2);
        assertThat(notificationCount(before)).isEqualTo(2);
        assertThat(notificationCount(after)).isEqualTo(2);
        assertThat(isReminded(before)).isTrue();
        assertThat(isReminded(after)).isTrue();
        // The broken reminder rolled back completely, including the notification that was valid.
        assertThat(notificationCount(broken)).isZero();
        assertThat(isReminded(broken)).isFalse();
        assertThat(jdbc.queryForObject("SELECT claimed_at IS NOT NULL FROM deadline_reminders WHERE id = ?",
                Boolean.class, broken)).isTrue();

        // A new scan right away must not resend the delivered ones, nor retry a claim that is still fresh.
        assertThat(service.scan()).isZero();
        assertThat(notificationCount(before)).isEqualTo(2);

        // Once the claim is stale and the cause is fixed, only the broken reminder is delivered.
        jdbc.update("UPDATE deadline_reminders SET claimed_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minus(Duration.ofHours(1))), broken);
        when(recipients.ofCourse(badCourse)).thenReturn(learners);

        assertThat(service.scan()).isEqualTo(1);
        assertThat(notificationCount(broken)).isEqualTo(2);
        assertThat(isReminded(broken)).isTrue();
        assertThat(notificationCount(before)).isEqualTo(2);
    }

    @Test
    void aHiddenCourseSendsNoReminderAndKeepsItForLater() {
        UUID course = data.course(instructor);
        jdbc.update("UPDATE courses SET status = 'HIDDEN' WHERE id = ?", course);
        List<UUID> learners = data.users(2);
        when(recipients.ofCourse(any())).thenReturn(learners);
        UUID reminder = data.reminder(course, instructor, "Hidden", inHours(2));

        assertThat(service.scan()).isZero();
        assertThat(notificationCount(reminder)).isZero();
        assertThat(isReminded(reminder)).isFalse();

        // Restored before the deadline: the next scan after the claim went stale delivers it.
        jdbc.update("UPDATE courses SET status = 'PUBLISHED' WHERE id = ?", course);
        jdbc.update("UPDATE deadline_reminders SET claimed_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minus(Duration.ofHours(1))), reminder);
        assertThat(service.scan()).isEqualTo(1);
        assertThat(notificationCount(reminder)).isEqualTo(2);
    }

    @Test
    void aReminderEditedOrDeletedAfterTheClaimIsNotSentWithTheOldData() {
        List<UUID> learners = data.users(1);
        Map<UUID, UUID> reminderOfCourse = new LinkedHashMap<>();
        for (int i = 0; i < 3; i++) {
            UUID course = data.course(instructor);
            reminderOfCourse.put(course, data.reminder(course, instructor, "Old " + i, inHours(2 + i)));
        }
        List<UUID> changed = new ArrayList<>();
        when(recipients.ofCourse(any())).thenAnswer(invocation -> {
            if (changed.isEmpty()) {
                // All three are claimed by now. While the first one is delivered, another connection renames one of
                // the others and deletes the last one.
                reminderOfCourse.forEach((course, reminder) -> {
                    if (!course.equals(invocation.getArgument(0))) {
                        changed.add(reminder);
                    }
                });
                CompletableFuture.runAsync(() -> {
                    jdbc.update("UPDATE deadline_reminders SET title = 'New' WHERE id = ?", changed.get(0));
                    jdbc.update("DELETE FROM deadline_reminders WHERE id = ?", changed.get(1));
                }).orTimeout(TIMEOUT.toSeconds(), TimeUnit.SECONDS).join();
            }
            return learners;
        });

        assertThat(service.scan()).isEqualTo(2);

        assertThat(jdbc.queryForObject("SELECT title FROM notifications WHERE reference_id = ?", String.class,
                changed.get(0))).isEqualTo("Deadline approaching: New");
        assertThat(notificationCount(changed.get(1))).isZero();
    }

    @Test
    void aRetriedReminderDoesNotDuplicateNotificationsAlreadyStored() {
        UUID course = data.course(instructor);
        List<UUID> learners = data.users(3);
        when(recipients.ofCourse(any())).thenReturn(learners);
        UUID reminder = data.reminder(course, instructor, "Retry", inHours(5));
        // A worker stored one notification and then died before it marked the reminder: simulate that state.
        jdbc.update("INSERT INTO notifications (id, user_id, type, title, reference_id, created_at) "
                + "VALUES (?, ?, 'DEADLINE_REMINDER', 'old', ?, now())", UUID.randomUUID(), learners.get(0), reminder);
        jdbc.update("UPDATE deadline_reminders SET claimed_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minus(Duration.ofHours(1))), reminder);

        assertThat(service.scan()).isEqualTo(1);

        assertThat(notificationCount(reminder)).isEqualTo(3);
        assertThat(isReminded(reminder)).isTrue();
    }

    @Test
    void theDatabaseRejectsASecondDeadlineNotificationForTheSameUserAndReminder() {
        UUID user = data.user();
        UUID reminder = UUID.randomUUID();
        String insert = "INSERT INTO notifications (id, user_id, type, title, reference_id, created_at) "
                + "VALUES (?, ?, ?, 't', ?, now())";
        jdbc.update(insert, UUID.randomUUID(), user, "DEADLINE_REMINDER", reminder);

        assertThatThrownBy(() -> jdbc.update(insert, UUID.randomUUID(), user, "DEADLINE_REMINDER", reminder))
                .isInstanceOf(DataIntegrityViolationException.class);
        // The index is partial: other notification types for the same reference are unaffected.
        jdbc.update(insert, UUID.randomUUID(), user, "COURSE_ANNOUNCEMENT", reminder);
    }

    @Test
    void onlyUnremindedDeadlinesInsideTheNext24HoursAreClaimed() {
        UUID course = data.course(instructor);
        data.reminder(course, instructor, "Too far", inHours(72));
        data.reminder(course, instructor, "Already past", inHours(-2));
        UUID done = data.reminder(course, instructor, "Done", inHours(3));
        jdbc.update("UPDATE deadline_reminders SET reminded_at = now() WHERE id = ?", done);
        UUID due = data.reminder(course, instructor, "Due", inHours(6));
        when(recipients.ofCourse(any())).thenReturn(List.of(data.user()));

        assertThat(service.scan()).isEqualTo(1);

        assertThat(isReminded(due)).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM deadline_reminders WHERE claimed_at IS NOT NULL",
                Integer.class)).isEqualTo(1);
    }
}
