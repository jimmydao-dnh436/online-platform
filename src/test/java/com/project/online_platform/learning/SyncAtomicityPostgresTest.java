package com.project.online_platform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
import com.project.online_platform.learning.LearningEvents.LessonCompleted;
import com.project.online_platform.learning.dto.request.SyncOperation;
import com.project.online_platform.learning.dto.request.SyncOperationType;
import com.project.online_platform.learning.dto.response.SyncResponse.Result;
import com.project.online_platform.learning.dto.response.SyncResponse.Status;
import com.project.online_platform.learning.service.OfflineSyncService;
import com.project.online_platform.support.ConcurrentRunner;
import com.project.online_platform.support.ConcurrentRunner.Outcome;
import com.project.online_platform.support.PostgresIntegrationTest;

/**
 * OFF-02 on a real PostgreSQL: applying an offline operation and storing its receipt are one transaction, so they
 * commit together or not at all. A mock cannot show this, so every claim is read back with plain SQL, and the events
 * are counted by a listener that sees only events of committed transactions.
 * <p>
 * The failure after the apply step is injected with a BEFORE INSERT trigger on {@code sync_operations} that fails for
 * one random operation id: the receipt insert then fails inside the database, exactly where a crash or a broken
 * receipt write would, and nothing else in the application is replaced. The trigger exists only for the duration of
 * the test that created it (the database is a disposable test database) and matches only that test's own id.
 * <p>
 * There is deliberately no class-level {@code @Transactional}: a rollback at the end of the test would hide whether
 * the service's own transactions commit and roll back as claimed.
 */
class SyncAtomicityPostgresTest extends PostgresIntegrationTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(60);
    private static final int RACE_ROUNDS = 8;
    /** Whole seconds in the past, so storing it in a TIMESTAMPTZ column and reading it back is exact. */
    private static final Instant RECORDED_AT = Instant.now().minus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

    /**
     * Records the events whose transaction committed. It is attached to the already running application context for
     * the duration of one test instead of being declared as a test bean: a test-only bean would give this class its
     * own cached Spring context, with its own connection pool, and the test database has a limited number of
     * connections. A plain listener would also fire for a transaction that is rolled back later, which is exactly the
     * case under test, so the event is only recorded from an after-commit callback (what a
     * {@code @TransactionalEventListener} does).
     */
    private static final class CommittedEvents implements ApplicationListener<PayloadApplicationEvent<?>> {
        private final List<LessonCompleted> lessonCompleted = new CopyOnWriteArrayList<>();
        private final List<CourseCompleted> courseCompleted = new CopyOnWriteArrayList<>();

        @Override
        public void onApplicationEvent(PayloadApplicationEvent<?> event) {
            Object payload = event.getPayload();
            if (!(payload instanceof LessonCompleted) && !(payload instanceof CourseCompleted)) {
                return;
            }
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    if (payload instanceof LessonCompleted lesson) {
                        lessonCompleted.add(lesson);
                    } else if (payload instanceof CourseCompleted course) {
                        courseCompleted.add(course);
                    }
                }
            });
        }
    }

    @Autowired
    private OfflineSyncService service;
    @Autowired
    private ApplicationEventMulticaster multicaster;

    private final CommittedEvents events = new CommittedEvents();

    private final List<UUID> seededUsers = new ArrayList<>();
    private final List<UUID> seededCourses = new ArrayList<>();
    private final List<UUID> seededCategories = new ArrayList<>();
    private final List<String> installedTriggers = new ArrayList<>();

    /** A seeded course: one chapter with a 600 s video, then a text lesson. */
    private record Course(UUID id, UUID video, UUID text) {
    }

    /** A learner whose video lesson is already completed, so the text lesson is open and completing it ends the course. */
    private record Learner(UUID user, UUID enrolment) {
    }

    @BeforeEach
    void listenForCommittedEvents() {
        multicaster.addApplicationListener(events);
    }

    @AfterEach
    void cleanUp() {
        multicaster.removeApplicationListener(events);
        installedTriggers.forEach(name -> {
            jdbc.execute("DROP TRIGGER IF EXISTS " + name + " ON sync_operations");
            jdbc.execute("DROP FUNCTION IF EXISTS " + name + "()");
        });
        // Wait until the asynchronous listeners (for example the Interaction listener of CourseCompleted, which writes
        // a notification) finished every event that mentions a seeded course or user; deleting those rows while a
        // listener still runs would raise foreign-key errors and leave unfinished event_publication rows behind.
        List<UUID> subjects = new ArrayList<>(seededCourses);
        subjects.addAll(seededUsers);
        for (UUID subject : subjects) {
            await().atMost(TIMEOUT).until(() -> jdbc.queryForObject("SELECT count(*) FROM event_publication "
                    + "WHERE completion_date IS NULL AND serialized_event LIKE ?", Integer.class,
                    "%" + subject + "%") == 0);
        }
        subjects.forEach(subject -> jdbc.update("DELETE FROM event_publication WHERE serialized_event LIKE ?",
                "%" + subject + "%"));
        // Courses cascade to sections, lessons, enrolments and lesson_progress; users cascade to sync_operations.
        seededCourses.forEach(id -> jdbc.update("DELETE FROM courses WHERE id = ?", id));
        seededCategories.forEach(id -> jdbc.update("DELETE FROM categories WHERE id = ?", id));
        seededUsers.forEach(id -> jdbc.update("DELETE FROM users WHERE id = ?", id));
    }

    // ------------------------------------------------------------------ a failure right after the apply step

    @Test
    void aFailureStoringTheReceiptLeavesNoProgressAndNoEventAndTheResendAppliesExactlyOnce() {
        Course course = seedCourse();
        Learner learner = seedLearnerWithVideoDone(course);
        UUID operation = UUID.randomUUID();
        SyncOperation op = complete(operation, course);
        long versionBefore = enrolmentVersion(learner);
        failReceiptInsertFor(operation);

        // The progress was written first (it is flushed before the receipt), then the receipt insert failed.
        assertThatThrownBy(() -> service.sync(learner.user(), List.of(op)))
                .satisfies(ex -> assertThat(rootMessage(ex)).contains("injected receipt failure"));

        assertThat(progressRowsOf(learner, course.text())).as("no progress of the failed operation").isZero();
        assertThat(count("SELECT count(*) FROM sync_operations WHERE operation_id = ?", operation)).isZero();
        assertThat(enrolmentVersion(learner)).as("the enrolment row was rolled back too").isEqualTo(versionBefore);
        assertThat(jdbc.queryForObject("SELECT status FROM enrolments WHERE id = ?", String.class, learner.enrolment()))
                .isEqualTo("ACTIVE");
        assertThat(lessonCompletedFor(course.text())).as("no committed event").isZero();
        assertThat(courseCompletedFor(course)).isZero();

        removeReceiptFailure();

        // The failure is over: the resend takes effect once, with its receipt, event and progress together.
        Result resend = only(learner.user(), op);
        assertThat(resend.status()).isEqualTo(Status.APPLIED);
        assertThat(progressRowsOf(learner, course.text())).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM sync_operations WHERE operation_id = ?", operation)).isEqualTo(1);
        assertThat(lessonCompletedFor(course.text())).isEqualTo(1);
        assertThat(courseCompletedFor(course)).isEqualTo(1);

        // And a further resend is a replay.
        assertThat(only(learner.user(), op)).satisfies(r -> {
            assertThat(r.status()).isEqualTo(Status.DUPLICATE);
            assertThat(r.previousStatus()).isEqualTo(Status.APPLIED);
        });
        assertThat(progressRowsOf(learner, course.text())).isEqualTo(1);
        assertThat(lessonCompletedFor(course.text())).isEqualTo(1);
    }

    @Test
    void aFailureOnTheSecondOperationOfABatchKeepsTheFirstOperationsCommit() {
        Course course = seedCourse();
        Learner learner = seedLearnerWithVideoDone(course);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        SyncOperation save = new SyncOperation(first, SyncOperationType.SAVE_POSITION.name(), course.id(), course.video(),
                10, null, RECORDED_AT);
        SyncOperation finish = new SyncOperation(second, SyncOperationType.COMPLETE_LESSON.name(), course.id(),
                course.text(), null, null, RECORDED_AT.plusSeconds(1));
        failReceiptInsertFor(second);

        // Each operation has its own transaction: the first is committed with its receipt before the second fails.
        assertThatThrownBy(() -> service.sync(learner.user(), List.of(save, finish)))
                .satisfies(ex -> assertThat(rootMessage(ex)).contains("injected receipt failure"));

        assertThat(count("SELECT count(*) FROM sync_operations WHERE operation_id = ?", first)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM sync_operations WHERE operation_id = ?", second)).isZero();
        assertThat(progressRowsOf(learner, course.text())).isZero();
    }

    // ------------------------------------------------------------------ resend

    @Test
    void aResendTakesNoSecondEffectAndPublishesNoSecondEvent() {
        Course course = seedCourse();
        Learner learner = seedLearnerWithVideoDone(course);
        SyncOperation op = complete(UUID.randomUUID(), course);

        assertThat(only(learner.user(), op).status()).isEqualTo(Status.APPLIED);
        String completedAt = completedAtOf(learner, course.text());
        long version = enrolmentVersion(learner);
        assertThat(lessonCompletedFor(course.text())).isEqualTo(1);
        assertThat(courseCompletedFor(course)).isEqualTo(1);

        for (int resend = 0; resend < 3; resend++) {
            assertThat(only(learner.user(), op).status()).isEqualTo(Status.DUPLICATE);
        }

        assertThat(progressRowsOf(learner, course.text())).isEqualTo(1);
        assertThat(completedAtOf(learner, course.text())).isEqualTo(completedAt);
        assertThat(enrolmentVersion(learner)).isEqualTo(version);
        assertThat(lessonCompletedFor(course.text())).isEqualTo(1);
        assertThat(courseCompletedFor(course)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM sync_operations WHERE operation_id = ?", op.operationId())).isEqualTo(1);
    }

    // ------------------------------------------------------------------ two requests, one operation id

    @Test
    void twoConcurrentRequestsWithTheSameOperationIdTakeEffectOnceAndTheLoserAnswersDuplicate() {
        for (int round = 0; round < RACE_ROUNDS; round++) {
            Course course = seedCourse();
            // The text lesson is not completed yet: both requests really write progress, an event and the receipt.
            Learner learner = seedLearnerWithVideoDone(course);
            SyncOperation op = complete(UUID.randomUUID(), course);

            List<Outcome<Result>> outcomes = ConcurrentRunner.repeat(2, () -> only(learner.user(), op), TIMEOUT);

            assertThat(outcomes).allSatisfy(o -> assertThat(o.error()).as("no exception escapes the service").isNull());
            assertThat(outcomes.stream().map(o -> o.value().status()).toList())
                    .containsExactlyInAnyOrder(Status.APPLIED, Status.DUPLICATE);
            Result loser = outcomes.stream().map(Outcome::value).filter(r -> r.status() == Status.DUPLICATE).findFirst()
                    .orElseThrow();
            assertThat(loser.previousStatus()).isEqualTo(Status.APPLIED);
            assertThat(progressRowsOf(learner, course.text())).as("one progress row, written once").isEqualTo(1);
            assertThat(count("SELECT count(*) FROM sync_operations WHERE operation_id = ?", op.operationId()))
                    .as("one receipt").isEqualTo(1);
            assertThat(lessonCompletedFor(course.text())).as("one committed LessonCompleted").isEqualTo(1);
            assertThat(courseCompletedFor(course)).isEqualTo(1);
        }
    }

    // ------------------------------------------------------------------ rejections

    @Test
    void aRejectionIsStoredAndAResendAnswersTheSameCodeWithoutAnyProgress() {
        Course course = seedCourse();
        Learner learner = seedLearnerWithVideoDone(course);
        UUID operation = UUID.randomUUID();
        // A lesson that is not part of the course: a business rule failure of this one operation.
        SyncOperation stray = new SyncOperation(operation, SyncOperationType.COMPLETE_LESSON.name(), course.id(),
                UUID.randomUUID(), null, null, RECORDED_AT);

        Result first = only(learner.user(), stray);

        assertThat(first.status()).isEqualTo(Status.REJECTED);
        assertThat(first.code()).isEqualTo("LESSON_NOT_FOUND");
        assertThat(jdbc.queryForObject("SELECT result || '|' || code FROM sync_operations WHERE operation_id = ?",
                String.class, operation)).isEqualTo("REJECTED|LESSON_NOT_FOUND");
        assertThat(progressRowsOf(learner, course.text())).isZero();

        Result again = only(learner.user(), stray);

        assertThat(again.status()).isEqualTo(Status.DUPLICATE);
        assertThat(again.previousStatus()).isEqualTo(Status.REJECTED);
        assertThat(again.code()).isEqualTo("LESSON_NOT_FOUND");
        assertThat(count("SELECT count(*) FROM sync_operations WHERE operation_id = ?", operation)).isEqualTo(1);
    }

    @Test
    void aRejectedOperationInABatchDoesNotRollBackItsNeighbours() {
        Course course = seedCourse();
        Learner learner = seedLearnerWithVideoDone(course);
        UUID rejected = UUID.randomUUID();
        UUID applied = UUID.randomUUID();
        SyncOperation stray = new SyncOperation(rejected, SyncOperationType.COMPLETE_LESSON.name(), course.id(),
                UUID.randomUUID(), null, null, RECORDED_AT);
        SyncOperation finish = new SyncOperation(applied, SyncOperationType.COMPLETE_LESSON.name(), course.id(),
                course.text(), null, null, RECORDED_AT.plusSeconds(1));

        List<Result> results = service.sync(learner.user(), List.of(stray, finish)).results();

        assertThat(results.get(0).status()).isEqualTo(Status.REJECTED);
        assertThat(results.get(1).status()).isEqualTo(Status.APPLIED);
        assertThat(count("SELECT count(*) FROM sync_operations WHERE operation_id IN (?, ?)", rejected, applied))
                .isEqualTo(2);
        assertThat(progressRowsOf(learner, course.text())).isEqualTo(1);
    }

    // ------------------------------------------------------------------ fault injection

    /** From now on inserting a receipt for {@code operation} fails inside PostgreSQL. */
    private void failReceiptInsertFor(UUID operation) {
        String name = "fail_receipt_" + operation.toString().replace("-", "");
        // The id comes from UUID.randomUUID(), so concatenating it into the DDL cannot inject anything.
        jdbc.execute("CREATE FUNCTION " + name + "() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN "
                + "IF NEW.operation_id = '" + operation + "' THEN RAISE EXCEPTION 'injected receipt failure'; END IF; "
                + "RETURN NEW; END $$");
        jdbc.execute("CREATE TRIGGER " + name + " BEFORE INSERT ON sync_operations FOR EACH ROW EXECUTE FUNCTION " + name
                + "()");
        installedTriggers.add(name);
    }

    private void removeReceiptFailure() {
        installedTriggers.forEach(name -> {
            jdbc.execute("DROP TRIGGER IF EXISTS " + name + " ON sync_operations");
            jdbc.execute("DROP FUNCTION IF EXISTS " + name + "()");
        });
        installedTriggers.clear();
    }

    private static String rootMessage(Throwable ex) {
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return String.valueOf(root.getMessage());
    }

    // ------------------------------------------------------------------ operations and reads

    private Result only(UUID user, SyncOperation op) {
        return service.sync(user, List.of(op)).results().get(0);
    }

    private static SyncOperation complete(UUID operation, Course course) {
        return new SyncOperation(operation, SyncOperationType.COMPLETE_LESSON.name(), course.id(), course.text(), null,
                null, RECORDED_AT);
    }

    private long lessonCompletedFor(UUID lesson) {
        return events.lessonCompleted.stream().filter(e -> e.lessonId().equals(lesson)).count();
    }

    private long courseCompletedFor(Course course) {
        return events.courseCompleted.stream().filter(e -> e.courseId().equals(course.id())).count();
    }

    private int progressRowsOf(Learner learner, UUID lesson) {
        return count("SELECT count(*) FROM lesson_progress WHERE enrolment_id = ? AND lesson_id = ? "
                + "AND completed_at IS NOT NULL", learner.enrolment(), lesson);
    }

    private String completedAtOf(Learner learner, UUID lesson) {
        return jdbc.queryForObject("SELECT completed_at::text FROM lesson_progress WHERE enrolment_id = ? AND lesson_id = ?",
                String.class, learner.enrolment(), lesson);
    }

    private long enrolmentVersion(Learner learner) {
        return jdbc.queryForObject("SELECT version FROM enrolments WHERE id = ?", Long.class, learner.enrolment());
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    // ------------------------------------------------------------------ seeding (test-only random data)

    private static String randomSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }

    private UUID seedUser() {
        UUID id = UUID.randomUUID();
        String name = "atom" + randomSuffix();
        jdbc.update("INSERT INTO users (id, username, email, display_name, password_hash) VALUES (?, ?, ?, ?, ?)", id,
                name, name + "@example.test", "Atomicity test", "not-a-real-hash");
        seededUsers.add(id);
        return id;
    }

    private Course seedCourse() {
        UUID instructor = seedUser();
        UUID category = UUID.randomUUID();
        jdbc.update("INSERT INTO categories (id, title, status, slug, created_at, created_by) VALUES (?, ?, 'PRIVATE', ?, ?, ?)",
                category, "Atomicity test", "atom-cat-" + randomSuffix(), now(), instructor);
        seededCategories.add(category);
        UUID courseId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO courses (id, category_id, instructor_id, title, slug, level, status, created_at, updated_at, published_at)
                VALUES (?, ?, ?, 'Atomicity test', ?, 'BEGINNER', 'PUBLISHED', ?, ?, ?)
                """, courseId, category, instructor, "atom-course-" + randomSuffix(), now(), now(), now());
        seededCourses.add(courseId);
        UUID section = UUID.randomUUID();
        jdbc.update("INSERT INTO sections (id, course_id, title, position) VALUES (?, ?, 'Chapter 1', 1)", section, courseId);
        UUID video = UUID.randomUUID();
        UUID text = UUID.randomUUID();
        insertLesson(video, section, "VIDEO", 600, 1);
        insertLesson(text, section, "TEXT", null, 2);
        return new Course(courseId, video, text);
    }

    private void insertLesson(UUID id, UUID section, String contentType, Integer durationSeconds, int position) {
        jdbc.update("INSERT INTO lessons (id, id_section, title, content_type, duration_seconds, position) "
                + "VALUES (?, ?, 'Lesson', ?, ?, ?)", id, section, contentType, durationSeconds, position);
    }

    private Learner seedLearnerWithVideoDone(Course course) {
        UUID user = seedUser();
        UUID enrolment = UUID.randomUUID();
        // last_accessed_at is older than RECORDED_AT so that applying the operation really changes the enrolment row.
        jdbc.update("INSERT INTO enrolments (id, user_id, course_id, status, last_lesson_id, last_accessed_at, enrolled_at) "
                + "VALUES (?, ?, ?, 'ACTIVE', ?, ?, ?)", enrolment, user, course.id(), course.video(),
                now().minusDays(30), now().minusDays(30));
        jdbc.update("INSERT INTO lesson_progress (id, enrolment_id, lesson_id, completed_at) VALUES (?, ?, ?, ?)",
                UUID.randomUUID(), enrolment, course.video(), now().minusDays(20));
        return new Learner(user, enrolment);
    }
}
