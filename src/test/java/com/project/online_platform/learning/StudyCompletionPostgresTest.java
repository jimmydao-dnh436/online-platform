package com.project.online_platform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationListener;
import org.springframework.context.PayloadApplicationEvent;
import org.springframework.context.event.ApplicationEventMulticaster;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.project.online_platform.learning.LearningEvents.CourseCompleted;
import com.project.online_platform.learning.dto.response.CompleteLessonResponse;
import com.project.online_platform.learning.service.StudyService;
import com.project.online_platform.support.ConcurrentRunner;
import com.project.online_platform.support.ConcurrentRunner.Outcome;
import com.project.online_platform.support.PostgresIntegrationTest;

/**
 * A learner who has completed every lesson must end with a COMPLETED enrolment and exactly one CourseCompleted event,
 * even when two lessons were completed at the same time. Two concurrent transactions that complete the last two
 * lessons each see "n-1 done" and neither finishes the course; when the operations carry an old recordedAt the
 * enrolment row is not even touched (the access time is not moved backwards), so no version conflict stops them.
 * The state they leave behind is seeded directly in the deterministic tests, and produced by a real race in the last.
 * <p>
 * Shares the Spring context of the other service-level PostgreSQL tests: the committed events are recorded by a
 * listener attached to the running context instead of a test-only bean.
 */
class StudyCompletionPostgresTest extends PostgresIntegrationTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(60);
    /** Older than the enrolment's last access, so recording the operation leaves the enrolment row unchanged. */
    private static final Instant OLD_RECORDED_AT = Instant.now().minus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

    private static final class CommittedCourseCompleted implements ApplicationListener<PayloadApplicationEvent<?>> {
        private final List<CourseCompleted> events = new CopyOnWriteArrayList<>();

        @Override
        public void onApplicationEvent(PayloadApplicationEvent<?> event) {
            if (event.getPayload() instanceof CourseCompleted completed) {
                // Only a committed transaction counts: a rolled-back one never announced anything.
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        events.add(completed);
                    }
                });
            }
        }
    }

    @Autowired
    private StudyService study;
    @Autowired
    private ApplicationEventMulticaster multicaster;

    private final CommittedCourseCompleted committed = new CommittedCourseCompleted();
    private final List<UUID> users = new ArrayList<>();
    private final List<UUID> courses = new ArrayList<>();
    private final List<UUID> categories = new ArrayList<>();

    private record Fixture(UUID user, UUID course, UUID enrolment, UUID lessonA, UUID lessonB) {
    }

    @BeforeEach
    void listen() {
        multicaster.addApplicationListener(committed);
    }

    @AfterEach
    void cleanUp() {
        multicaster.removeApplicationListener(committed);
        // Asynchronous listeners of CourseCompleted (notifications) must finish before their rows are deleted.
        List<UUID> subjects = new ArrayList<>(courses);
        subjects.addAll(users);
        for (UUID subject : subjects) {
            await().atMost(TIMEOUT).until(() -> jdbc.queryForObject("SELECT count(*) FROM event_publication "
                    + "WHERE completion_date IS NULL AND serialized_event LIKE ?", Integer.class,
                    "%" + subject + "%") == 0);
            jdbc.update("DELETE FROM event_publication WHERE serialized_event LIKE ?", "%" + subject + "%");
        }
        courses.forEach(id -> jdbc.update("DELETE FROM courses WHERE id = ?", id));
        categories.forEach(id -> jdbc.update("DELETE FROM categories WHERE id = ?", id));
        users.forEach(id -> jdbc.update("DELETE FROM users WHERE id = ?", id));
    }

    /** A course of two TEXT lessons and a learner enrolled with {@code completedLessons} of them already done. */
    private Fixture seed(boolean lessonADone, boolean lessonBDone) {
        UUID instructor = seedUser();
        UUID user = seedUser();
        UUID category = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now();
        jdbc.update("INSERT INTO categories (id, title, status, slug, created_at, created_by) "
                + "VALUES (?, 'Completion test', 'PRIVATE', ?, ?, ?)", category, "cmp-cat-" + category, now, instructor);
        categories.add(category);
        UUID course = UUID.randomUUID();
        jdbc.update("INSERT INTO courses (id, category_id, instructor_id, title, slug, level, status, created_at, "
                + "updated_at, published_at) VALUES (?, ?, ?, 'Completion test', ?, 'BEGINNER', 'PUBLISHED', ?, ?, ?)",
                course, category, instructor, "cmp-course-" + course, now, now, now);
        courses.add(course);
        UUID section = UUID.randomUUID();
        jdbc.update("INSERT INTO sections (id, course_id, title, position) VALUES (?, ?, 'Chapter 1', 1)", section, course);
        UUID lessonA = UUID.randomUUID();
        UUID lessonB = UUID.randomUUID();
        jdbc.update("INSERT INTO lessons (id, id_section, title, content_type, position) VALUES (?, ?, 'A', 'TEXT', 1)",
                lessonA, section);
        jdbc.update("INSERT INTO lessons (id, id_section, title, content_type, position) VALUES (?, ?, 'B', 'TEXT', 2)",
                lessonB, section);
        UUID enrolment = UUID.randomUUID();
        jdbc.update("INSERT INTO enrolments (id, user_id, course_id, status, last_lesson_id, last_accessed_at, "
                + "enrolled_at) VALUES (?, ?, ?, 'ACTIVE', ?, ?, ?)", enrolment, user, course, lessonA,
                now.minusHours(1), now.minusDays(30));
        if (lessonADone) {
            markDone(enrolment, lessonA);
        }
        if (lessonBDone) {
            markDone(enrolment, lessonB);
        }
        return new Fixture(user, course, enrolment, lessonA, lessonB);
    }

    private void markDone(UUID enrolment, UUID lesson) {
        jdbc.update("INSERT INTO lesson_progress (id, enrolment_id, lesson_id, completed_at) VALUES (?, ?, ?, now())",
                UUID.randomUUID(), enrolment, lesson);
    }

    private UUID seedUser() {
        UUID id = UUID.randomUUID();
        String token = id.toString().replace("-", "").substring(0, 16);
        jdbc.update("INSERT INTO users (id, username, email, display_name, password_hash) VALUES (?, ?, ?, ?, ?)",
                id, "u" + token, "u" + token + "@example.test", "Test " + token, "not-a-real-hash");
        users.add(id);
        return id;
    }

    private String statusOf(Fixture f) {
        return jdbc.queryForObject("SELECT status FROM enrolments WHERE id = ?", String.class, f.enrolment());
    }

    private long committedCourseCompleted(Fixture f) {
        return committed.events.stream().filter(e -> e.courseId().equals(f.course())).count();
    }

    @Test
    void completingAnAlreadyCompletedLessonFinishesACourseWhoseLessonsAreAllDone() {
        Fixture f = seed(true, true); // the state two concurrent completions leave behind: all done, still ACTIVE

        study.complete(f.user(), f.course(), f.lessonB(), OLD_RECORDED_AT);

        assertThat(statusOf(f)).isEqualTo("COMPLETED");
        assertThat(jdbc.queryForObject("SELECT completed_at FROM enrolments WHERE id = ?", Object.class, f.enrolment()))
                .isNotNull();
        assertThat(committedCourseCompleted(f)).isEqualTo(1);
    }

    @Test
    void openingTheOutlineRepairsAnEnrolmentStuckActiveAtFullProgress() {
        Fixture f = seed(true, true);

        study.outline(f.user(), f.course());

        assertThat(statusOf(f)).isEqualTo("COMPLETED");
        assertThat(committedCourseCompleted(f)).isEqualTo(1);
    }

    @Test
    void repeatedCompletionAndOutlineReadsAnnounceTheCourseCompletionOnlyOnce() {
        Fixture f = seed(true, true);

        study.complete(f.user(), f.course(), f.lessonB(), OLD_RECORDED_AT);
        study.complete(f.user(), f.course(), f.lessonB(), OLD_RECORDED_AT);
        study.outline(f.user(), f.course());
        study.outline(f.user(), f.course());

        assertThat(statusOf(f)).isEqualTo("COMPLETED");
        assertThat(committedCourseCompleted(f)).isEqualTo(1);
    }

    @Test
    void anOutlineOfAnUnfinishedCourseChangesNothing() {
        Fixture f = seed(true, false);

        study.outline(f.user(), f.course());

        assertThat(statusOf(f)).isEqualTo("ACTIVE");
        assertThat(committedCourseCompleted(f)).isZero();
    }

    @Test
    void twoLessonsCompletedAtTheSameTimeWithOldTimestampsEndWithACompletedCourse() {
        Fixture f = seed(false, false);

        List<Outcome<CompleteLessonResponse>> outcomes = ConcurrentRunner.run(List.of(
                () -> study.complete(f.user(), f.course(), f.lessonA(), OLD_RECORDED_AT),
                () -> study.complete(f.user(), f.course(), f.lessonB(), OLD_RECORDED_AT)), TIMEOUT);

        outcomes.forEach(o -> assertThat(o.succeeded()).as("complete: %s", o.error()).isTrue());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM lesson_progress WHERE enrolment_id = ? "
                + "AND completed_at IS NOT NULL", Integer.class, f.enrolment())).isEqualTo(2);
        // If the two transactions interleaved, neither saw the other's lesson. The next read of the course repairs it.
        study.outline(f.user(), f.course());
        assertThat(statusOf(f)).isEqualTo("COMPLETED");
        assertThat(committedCourseCompleted(f)).isEqualTo(1);
    }
}
