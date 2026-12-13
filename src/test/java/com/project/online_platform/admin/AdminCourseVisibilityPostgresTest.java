package com.project.online_platform.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.project.online_platform.admin.dto.ChangeCourseVisibilityRequest.Visibility;
import com.project.online_platform.admin.service.CourseModerationService;
import com.project.online_platform.course.CoursePostgresTestBase;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.course.dto.request.UpdateCourseRequest;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.service.CourseService;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.support.ConcurrentRunner;
import com.project.online_platform.support.ConcurrentRunner.Outcome;

/**
 * Real PostgreSQL: the administrator's hide and restore of a course (FR-ADM-04) against the owner's own visibility
 * and edit paths. It asserts on stored rows (status, the {@code hidden_by_admin} flag, {@code version}, audit rows,
 * event publications), because the defects fixed here are about what is written and how often.
 * <p>
 * The ordering tests avoid sleeps: a transaction keeps the course row lock open until the competing request is seen
 * waiting for it in {@code pg_stat_activity}, then commits.
 */
class AdminCourseVisibilityPostgresTest extends CoursePostgresTestBase {

    /** Hibernate's PESSIMISTIC_WRITE on PostgreSQL: the competitor is blocked on the course row. */
    private static final String COURSE_LOCK_STATEMENT = "for no key update";

    @Autowired
    private CourseModerationService moderation;
    @Autowired
    private CourseService courseService;

    private final List<UUID> seededCourses = new ArrayList<>();
    private UUID owner;
    private UUID adminA;
    private UUID adminB;

    /** A course with one chapter and one lesson with material (publishable), already in the given status. */
    private UUID seedCourseWithContent(String status) {
        owner = seedUser();
        adminA = seedUser();
        adminB = seedUser();
        UUID category = seedCategory(owner, "PUBLIC");
        UUID course = seedCourse(owner, category, "Moderated " + UUID.randomUUID(), "moderated-" + UUID.randomUUID(),
                status);
        seedPublishableContent(course);
        seededCourses.add(course);
        return course;
    }

    /**
     * Runs before the base class removes users: wait until the Interaction listener finished every event of these
     * courses (it writes a notification that points at the owner), then remove the rows that reference the seeded
     * users and are not removed by the base class.
     */
    @AfterEach
    void removeModerationRows() {
        for (UUID course : seededCourses) {
            await().atMost(TIMEOUT).until(() -> jdbc.queryForObject("SELECT count(*) FROM event_publication "
                    + "WHERE completion_date IS NULL AND serialized_event LIKE ?", Integer.class,
                    "%" + course + "%") == 0);
            jdbc.update("DELETE FROM event_publication WHERE serialized_event LIKE ?", "%" + course + "%");
            jdbc.update("DELETE FROM audit_entry_details WHERE audit_entry_id IN "
                    + "(SELECT id FROM audit_entries WHERE target_id = ?)", course);
            jdbc.update("DELETE FROM audit_entries WHERE target_id = ?", course);
        }
        seededCourses.clear();
    }

    private static String codeOf(Throwable error) {
        assertThat(error).isInstanceOf(ApiException.class);
        return ((ApiException) error).getCode();
    }

    private String statusOf(UUID course) {
        return jdbc.queryForObject("SELECT status FROM courses WHERE id = ?", String.class, course);
    }

    private boolean hiddenByAdmin(UUID course) {
        return jdbc.queryForObject("SELECT hidden_by_admin FROM courses WHERE id = ?", Boolean.class, course);
    }

    private int audits(UUID course, String action) {
        return jdbc.queryForObject("SELECT count(*) FROM audit_entries WHERE target_id = ? AND action = ?",
                Integer.class, course, action);
    }

    /** Publications of the "course hidden" event of this course, one row per listener (only Interaction listens). */
    private int hideEvents(UUID course) {
        return jdbc.queryForObject("SELECT count(*) FROM event_publication WHERE event_type LIKE ? "
                + "AND serialized_event LIKE ?", Integer.class, "%CourseHiddenByAdmin", "%" + course + "%");
    }

    private static UpdateCourseRequest rename(String title, Long expectedVersion) {
        return new UpdateCourseRequest(title, null, null, null, null, null, null, expectedVersion);
    }

    // ------------------------------------------------------------------ two administrators at once

    @Test
    void twoAdministratorsHidingTheSameCourseAtOnceWriteOneAuditEntryAndPublishOneEvent() {
        UUID course = seedCourseWithContent("PUBLISHED");

        List<Callable<CourseRef>> tasks = List.of(
                () -> moderation.changeVisibility(adminA, course, Visibility.HIDDEN, "first"),
                () -> moderation.changeVisibility(adminB, course, Visibility.HIDDEN, "second"));
        List<Outcome<CourseRef>> outcomes = ConcurrentRunner.run(tasks, TIMEOUT);

        // Both calls succeed (the second is an idempotent repeat), but only one of them changed anything.
        outcomes.forEach(o -> assertThat(o.succeeded()).as("outcome: %s", o.error()).isTrue());
        assertThat(statusOf(course)).isEqualTo("HIDDEN");
        assertThat(hiddenByAdmin(course)).isTrue();
        assertThat(audits(course, "COURSE_HIDDEN")).isEqualTo(1);
        assertThat(hideEvents(course)).isEqualTo(1);
        // One write, so the version moved exactly once.
        assertThat(versionOf(course)).isEqualTo(1);
    }

    @Test
    void anAdministratorQueuedBehindAnUncommittedHideSeesItAndRecordsNothing() throws Exception {
        UUID course = seedCourseWithContent("PUBLISHED");
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<CourseRef>> second = new AtomicReference<>();
        try {
            // Admin A holds the course row (hide not committed yet). Admin B reaches the same lock and waits; when
            // A commits, B re-reads the row as HIDDEN, so its hide is a repeat and must leave no second trace.
            holdLockUntilCompetitorWaits(() -> {
                moderation.changeVisibility(adminA, course, Visibility.HIDDEN, "first");
                second.set(pool.submit(() -> moderation.changeVisibility(adminB, course, Visibility.HIDDEN, "second")));
            }, COURSE_LOCK_STATEMENT);

            assertThat(second.get().get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).visibility()).isEqualTo("HIDDEN");
        } finally {
            pool.shutdownNow();
        }

        assertThat(audits(course, "COURSE_HIDDEN")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT actor_id FROM audit_entries WHERE target_id = ?", UUID.class, course))
                .as("the administrator who really changed it").isEqualTo(adminA);
        assertThat(hideEvents(course)).isEqualTo(1);
        assertThat(versionOf(course)).isEqualTo(1);
    }

    @Test
    void hidingTwiceInARowWritesOneAuditEntryAndOneEvent() {
        UUID course = seedCourseWithContent("PUBLISHED");

        moderation.changeVisibility(adminA, course, Visibility.HIDDEN, "first");
        moderation.changeVisibility(adminA, course, Visibility.HIDDEN, "again");

        assertThat(audits(course, "COURSE_HIDDEN")).isEqualTo(1);
        assertThat(hideEvents(course)).isEqualTo(1);
        assertThat(versionOf(course)).isEqualTo(1);
    }

    // ------------------------------------------------------------------ the flag makes the hide the administrator's

    @Test
    void anAdministratorHideCannotBeUndoneByTheOwnerAndTheOwnersStaleFormConflicts() {
        UUID course = seedCourseWithContent("PUBLISHED");
        // The owner opened the editor at version 0, before the administrator acted.
        long versionTheOwnerSaw = versionOf(course);

        moderation.changeVisibility(adminA, course, Visibility.HIDDEN, "copyright");

        assertThat(statusOf(course)).isEqualTo("HIDDEN");
        assertThat(hiddenByAdmin(course)).as("the flag the owner check relies on").isTrue();
        assertThat(versionOf(course)).isEqualTo(versionTheOwnerSaw + 1);

        // Owner restore with the current version: refused because an administrator hid it.
        assertThatThrownBy(() -> courseService.changeVisibility(owner, course, CourseStatus.PUBLISHED,
                versionOf(course)))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("COURSE_HIDDEN_BY_ADMIN"));
        // Owner edit built from the old form: the version moved, so the stale write is refused.
        assertThatThrownBy(() -> courseService.updateCourse(owner, course, rename("Late edit", versionTheOwnerSaw)))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("COURSE_VERSION_CONFLICT"));

        assertThat(statusOf(course)).isEqualTo("HIDDEN");
        assertThat(hiddenByAdmin(course)).isTrue();
    }

    @Test
    void anAdministratorRestoreOfAHideItMadeLetsTheOwnerWorkAgain() {
        UUID course = seedCourseWithContent("PUBLISHED");
        moderation.changeVisibility(adminA, course, Visibility.HIDDEN, "copyright");

        CourseRef restored = moderation.changeVisibility(adminB, course, Visibility.PUBLISHED, "resolved");

        assertThat(restored.visibility()).isEqualTo("PUBLISHED");
        assertThat(statusOf(course)).isEqualTo("PUBLISHED");
        assertThat(hiddenByAdmin(course)).isFalse();
        assertThat(audits(course, "COURSE_RESTORED")).isEqualTo(1);
        assertThat(versionOf(course)).isEqualTo(2);
        // The owner is no longer blocked: hide and publish again with the current versions.
        courseService.changeVisibility(owner, course, CourseStatus.HIDDEN, versionOf(course));
        assertThat(statusOf(course)).isEqualTo("HIDDEN");
        assertThat(hiddenByAdmin(course)).as("an owner hide is not an administrator hide").isFalse();
        courseService.changeVisibility(owner, course, CourseStatus.PUBLISHED, versionOf(course));
        assertThat(statusOf(course)).isEqualTo("PUBLISHED");
    }

    @Test
    void repeatingARestoreWritesNoSecondAuditEntry() {
        UUID course = seedCourseWithContent("PUBLISHED");
        moderation.changeVisibility(adminA, course, Visibility.HIDDEN, null);
        moderation.changeVisibility(adminA, course, Visibility.PUBLISHED, null);
        long version = versionOf(course);

        moderation.changeVisibility(adminB, course, Visibility.PUBLISHED, null);

        assertThat(audits(course, "COURSE_RESTORED")).isEqualTo(1);
        assertThat(versionOf(course)).as("a repeat writes nothing").isEqualTo(version);
    }

    // ------------------------------------------------------------------ refusals leave the course untouched

    @Test
    void anAdministratorCannotHideADraftCourse() {
        UUID course = seedCourseWithContent("DRAFT");

        assertThatThrownBy(() -> moderation.changeVisibility(adminA, course, Visibility.HIDDEN, null))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("INVALID_VISIBILITY_CHANGE"));

        assertThat(statusOf(course)).isEqualTo("DRAFT");
        assertThat(hiddenByAdmin(course)).isFalse();
        assertThat(versionOf(course)).isZero();
        assertThat(audits(course, "COURSE_HIDDEN")).isZero();
        assertThat(hideEvents(course)).isZero();
    }

    @Test
    void anAdministratorCannotRestoreACourseItsOwnerHid() {
        UUID course = seedCourseWithContent("PUBLISHED");
        // The owner's own hide (flag stays false).
        courseService.changeVisibility(owner, course, CourseStatus.HIDDEN, versionOf(course));

        assertThatThrownBy(() -> moderation.changeVisibility(adminA, course, Visibility.PUBLISHED, null))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("COURSE_NOT_HIDDEN_BY_ADMIN"));

        assertThat(statusOf(course)).isEqualTo("HIDDEN");
        assertThat(audits(course, "COURSE_RESTORED")).isZero();
    }

    @Test
    void anAdministratorCannotRestoreACourseThatLostItsContent() {
        UUID course = seedCourseWithContent("PUBLISHED");
        moderation.changeVisibility(adminA, course, Visibility.HIDDEN, null);
        // Content is frozen through the API after publishing, so the rows are removed directly to model old data.
        jdbc.update("DELETE FROM lessons WHERE id_section IN (SELECT id FROM sections WHERE course_id = ?)", course);

        assertThatThrownBy(() -> moderation.changeVisibility(adminB, course, Visibility.PUBLISHED, null))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("COURSE_NOT_READY_TO_PUBLISH"));

        assertThat(statusOf(course)).isEqualTo("HIDDEN");
        assertThat(hiddenByAdmin(course)).as("the refused restore keeps the hide in force").isTrue();
        assertThat(audits(course, "COURSE_RESTORED")).isZero();
    }

    @Test
    void anUnknownCourseIsNotFound() {
        seedCourseWithContent("PUBLISHED");

        assertThatThrownBy(() -> moderation.changeVisibility(adminA, UUID.randomUUID(), Visibility.HIDDEN, null))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("COURSE_NOT_FOUND"));
    }

    /**
     * An owner request that queues behind an uncommitted administrator hide waits for the row lock, and after the
     * commit finds the course changed under it. It carried the version the owner's form was loaded with, which the
     * administrator's write made stale, so it is refused with 409 and changes nothing.
     */
    @Test
    void anOwnerRequestQueuedBehindAnAdministratorHideIsRefusedAsStale() throws Exception {
        UUID course = seedCourseWithContent("PUBLISHED");
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<?>> ownerRestore = new AtomicReference<>();
        try {
            // The administrator's hide is not committed yet; the owner's restore waits for the row lock.
            holdLockUntilCompetitorWaits(() -> {
                moderation.changeVisibility(adminA, course, Visibility.HIDDEN, "copyright");
                ownerRestore.set(pool.submit(() -> courseService.changeVisibility(owner, course,
                        CourseStatus.PUBLISHED, 0L)));
            }, COURSE_LOCK_STATEMENT);

            // The owner's call carried version 0, which the administrator's write made stale.
            assertThatThrownBy(() -> ownerRestore.get().get(TIMEOUT.toSeconds(), TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .satisfies(e -> assertThat(codeOf(e.getCause())).isEqualTo("COURSE_VERSION_CONFLICT"));
        } finally {
            pool.shutdownNow();
        }
        assertThat(statusOf(course)).isEqualTo("HIDDEN");
        assertThat(hiddenByAdmin(course)).isTrue();
    }
}
