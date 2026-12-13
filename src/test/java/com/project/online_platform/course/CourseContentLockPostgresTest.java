package com.project.online_platform.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.project.online_platform.course.dto.request.CreateLessonRequest;
import com.project.online_platform.course.dto.request.CreateSectionRequest;
import com.project.online_platform.course.dto.request.ReorderRequest;
import com.project.online_platform.course.dto.request.UpdateSectionRequest;
import com.project.online_platform.course.dto.request.UpdateLessonRequest;
import com.project.online_platform.course.entity.ContentType;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.service.CourseContentService;
import com.project.online_platform.course.service.CourseService;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.support.ConcurrentRunner;
import com.project.online_platform.support.ConcurrentRunner.Outcome;

/**
 * Real PostgreSQL: every content write takes the course row lock first and refuses once the course left DRAFT, so
 * publishing and content edits of one course run strictly one after the other. The ordering tests do not guess
 * with sleeps: a transaction keeps the lock open until the competing request is seen waiting for it in
 * {@code pg_stat_activity}, then commits.
 */
class CourseContentLockPostgresTest extends CoursePostgresTestBase {

    /** Hibernate's PESSIMISTIC_WRITE on PostgreSQL; the fragment identifies the competitor blocked on the course row. */
    private static final String COURSE_LOCK_STATEMENT = "for no key update";

    @Autowired
    private CourseContentService contentService;
    @Autowired
    private CourseService courseService;

    private UUID owner;
    private UUID course;
    private UUID section;
    private UUID lesson;

    /** A DRAFT course; with {@code withLesson} it has one chapter holding one lesson with material (publishable). */
    private void seedDraft(boolean withLesson) {
        owner = seedUser();
        UUID category = seedCategory(owner, "PUBLIC");
        course = seedCourse(owner, category, "Locked " + UUID.randomUUID(), "locked-" + UUID.randomUUID(), "DRAFT");
        section = UUID.randomUUID();
        jdbc.update("INSERT INTO sections (id, course_id, title, position) VALUES (?, ?, 'Chapter', 1)",
                section, course);
        if (withLesson) {
            lesson = UUID.randomUUID();
            jdbc.update("INSERT INTO lessons (id, id_section, title, content_type, content_url, duration_seconds, "
                            + "position) VALUES (?, ?, 'Lesson', 'VIDEO', 'https://example.test/v.mp4', 60, 1)",
                    lesson, section);
        }
    }

    private static CreateLessonRequest textLesson(String title) {
        return new CreateLessonRequest(title, null, ContentType.TEXT, null, "body", null);
    }

    private static String codeOf(Throwable error) {
        assertThat(error).isInstanceOf(ApiException.class);
        return ((ApiException) error).getCode();
    }

    private String statusOf(UUID courseId) {
        return jdbc.queryForObject("SELECT status FROM courses WHERE id = ?", String.class, courseId);
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    // ------------------------------------------------------------------ order of publish and content writes

    @Test
    void aContentWriteQueuedBehindAPublishSeesThePublishedStatusAndStoresNothing() throws Exception {
        seedDraft(true);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<?>> lateWrite = new AtomicReference<>();
        try {
            // The publish holds the course row and is not committed yet. The chapter write reaches the lock, waits,
            // and after the commit re-reads the row as PUBLISHED, so it must be refused.
            holdLockUntilCompetitorWaits(() -> {
                courseService.changeVisibility(owner, course, CourseStatus.PUBLISHED, 0L);
                lateWrite.set(pool.submit(() -> contentService.createSection(owner, course,
                        new CreateSectionRequest("Late chapter", null))));
            }, COURSE_LOCK_STATEMENT);

            assertThatThrownBy(() -> lateWrite.get().get(TIMEOUT.toSeconds(), TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .satisfies(e -> assertThat(codeOf(e.getCause())).isEqualTo("COURSE_CONTENT_LOCKED"));
        } finally {
            pool.shutdownNow();
        }

        assertThat(statusOf(course)).isEqualTo("PUBLISHED");
        assertThat(count("SELECT count(*) FROM sections WHERE course_id = ?", course)).isEqualTo(1);
    }

    @Test
    void aPublishQueuedBehindALessonDeleteSeesTheEmptyCourseAndIsRefused() throws Exception {
        seedDraft(true);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<?>> publish = new AtomicReference<>();
        try {
            // The delete removes the only lesson and is not committed yet. Without the course lock the publish
            // would count that lesson and commit a PUBLISHED course with no lesson at all.
            holdLockUntilCompetitorWaits(() -> {
                contentService.deleteLesson(owner, course, section, lesson);
                publish.set(pool.submit(() -> courseService.changeVisibility(owner, course,
                        CourseStatus.PUBLISHED, 0L)));
            }, COURSE_LOCK_STATEMENT);

            assertThatThrownBy(() -> publish.get().get(TIMEOUT.toSeconds(), TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .satisfies(e -> assertThat(codeOf(e.getCause())).isEqualTo("COURSE_NOT_READY_TO_PUBLISH"));
        } finally {
            pool.shutdownNow();
        }

        assertThat(statusOf(course)).isEqualTo("DRAFT");
        assertThat(count("SELECT count(*) FROM lessons WHERE id_section = ?", section)).isZero();
    }

    @Test
    void aPublishQueuedBehindALessonAddSeesTheNewLessonAndSucceeds() throws Exception {
        seedDraft(false);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<?>> publish = new AtomicReference<>();
        try {
            // The chapter exists but has no lesson. The add is not committed yet; the publish waits for it and then
            // finds the lesson, which would be missed by a publish that read the lesson count without the lock.
            holdLockUntilCompetitorWaits(() -> {
                contentService.createLesson(owner, course, section,
                        new CreateLessonRequest("First", null, ContentType.VIDEO, "https://example.test/v.mp4", null,
                                30));
                publish.set(pool.submit(() -> courseService.changeVisibility(owner, course,
                        CourseStatus.PUBLISHED, 0L)));
            }, COURSE_LOCK_STATEMENT);

            publish.get().get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(statusOf(course)).isEqualTo("PUBLISHED");
        assertThat(count("SELECT count(*) FROM lessons WHERE id_section = ?", section)).isEqualTo(1);
    }

    @Test
    void aPublishRacingWithLessonAddsLeavesAConsistentCourseWhoseAddsWereRefusedOrAccepted() {
        seedDraft(true);
        List<Callable<Object>> tasks = new java.util.ArrayList<>();
        tasks.add(() -> courseService.changeVisibility(owner, course, CourseStatus.PUBLISHED, 0L));
        for (int i = 0; i < 4; i++) {
            String title = "Racing " + i;
            tasks.add(() -> contentService.createLesson(owner, course, section, textLesson(title)));
        }

        List<Outcome<Object>> outcomes = ConcurrentRunner.run(tasks, TIMEOUT);

        // The publish always succeeds (the seeded lesson already has material), whatever the order of the adds.
        assertThat(outcomes.get(0).succeeded()).as("publish: %s", outcomes.get(0).error()).isTrue();
        long accepted = outcomes.stream().skip(1).filter(Outcome::succeeded).count();
        outcomes.stream().skip(1).filter(o -> !o.succeeded())
                .forEach(o -> assertThat(codeOf(o.error())).isEqualTo("COURSE_CONTENT_LOCKED"));
        // Every add that was reported as success is stored, every refused one is not, and positions have no gap.
        assertThat(statusOf(course)).isEqualTo("PUBLISHED");
        assertThat(count("SELECT count(*) FROM lessons WHERE id_section = ?", section)).isEqualTo(1 + (int) accepted);
        assertContiguousPositions("lessons", "id_section", section);
    }

    // ------------------------------------------------------------------ the remaining writes queue on the course lock

    private UUID section2;
    private UUID lesson2;

    /**
     * A DRAFT course with two chapters (the second one empty) and two lessons with material in the first, so that
     * reordering and deleting have something to act on. {@code seedDraft(true)} already created chapter 1/lesson 1.
     */
    private void seedStructure() {
        seedDraft(true);
        section2 = UUID.randomUUID();
        jdbc.update("INSERT INTO sections (id, course_id, title, position) VALUES (?, ?, 'Chapter 2', 2)",
                section2, course);
        lesson2 = UUID.randomUUID();
        jdbc.update("INSERT INTO lessons (id, id_section, title, content_type, content_url, duration_seconds, "
                        + "position) VALUES (?, ?, 'Lesson 2', 'VIDEO', 'https://example.test/v2.mp4', 60, 2)",
                lesson2, section);
    }

    /** What a competitor sees when the lock holder only sits on the course row without changing the course. */
    private void holdTheCourseRow() {
        jdbc.queryForObject("SELECT id FROM courses WHERE id = ? FOR NO KEY UPDATE", UUID.class, course);
    }

    /**
     * Starts {@code competitor} while {@code holder} owns the course row in an open transaction, keeps that
     * transaction open until the competitor is seen waiting on the row, commits, and returns the competitor's future.
     * If the competitor did not take the row lock it would never be seen waiting and this fails by timeout.
     */
    private <T> Future<T> queueBehind(Runnable holder, Callable<T> competitor, ExecutorService pool) {
        AtomicReference<Future<T>> started = new AtomicReference<>();
        holdLockUntilCompetitorWaits(() -> {
            holder.run();
            started.set(pool.submit(competitor));
        }, COURSE_LOCK_STATEMENT);
        return started.get();
    }

    private void publishInsideTheHolderTransaction() {
        courseService.changeVisibility(owner, course, CourseStatus.PUBLISHED, 0L);
    }

    private static void assertLocked(Future<?> competitor) {
        assertThatThrownBy(() -> competitor.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .satisfies(e -> assertThat(codeOf(e.getCause())).isEqualTo("COURSE_CONTENT_LOCKED"));
    }

    private String sectionTitle(UUID id) {
        return jdbc.queryForObject("SELECT title FROM sections WHERE id = ?", String.class, id);
    }

    private int sectionPosition(UUID id) {
        return jdbc.queryForObject("SELECT position FROM sections WHERE id = ?", Integer.class, id);
    }

    private int lessonPosition(UUID id) {
        return jdbc.queryForObject("SELECT position FROM lessons WHERE id = ?", Integer.class, id);
    }

    @Test
    void updateSectionWaitsForTheCourseLockThenAppliesWhenTheCourseIsStillDraft() throws Exception {
        seedStructure();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            queueBehind(this::holdTheCourseRow, () -> contentService.updateSection(owner, course, section,
                    new UpdateSectionRequest("Renamed", null)), pool).get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(sectionTitle(section)).isEqualTo("Renamed");
    }

    @Test
    void updateSectionQueuedBehindAPublishIsRefusedAndChangesNothing() throws Exception {
        seedStructure();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            assertLocked(queueBehind(this::publishInsideTheHolderTransaction, () -> contentService.updateSection(
                    owner, course, section, new UpdateSectionRequest("Renamed", null)), pool));
        } finally {
            pool.shutdownNow();
        }

        assertThat(sectionTitle(section)).isEqualTo("Chapter");
        assertThat(statusOf(course)).isEqualTo("PUBLISHED");
    }

    @Test
    void deleteSectionWaitsForTheCourseLockThenDeletesWhenTheCourseIsStillDraft() throws Exception {
        seedStructure();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            queueBehind(this::holdTheCourseRow, () -> {
                contentService.deleteSection(owner, course, section2);
                return null;
            }, pool).get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(count("SELECT count(*) FROM sections WHERE id = ?", section2)).isZero();
    }

    @Test
    void deleteSectionQueuedBehindAPublishIsRefusedAndKeepsTheSection() throws Exception {
        seedStructure();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            assertLocked(queueBehind(this::publishInsideTheHolderTransaction, () -> {
                contentService.deleteSection(owner, course, section2);
                return null;
            }, pool));
        } finally {
            pool.shutdownNow();
        }

        assertThat(count("SELECT count(*) FROM sections WHERE id = ?", section2)).isEqualTo(1);
    }

    @Test
    void reorderSectionsWaitsForTheCourseLockThenReordersWhenTheCourseIsStillDraft() throws Exception {
        seedStructure();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            queueBehind(this::holdTheCourseRow, () -> contentService.reorderSections(owner, course,
                    new ReorderRequest(List.of(section2, section))), pool).get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(sectionPosition(section2)).isEqualTo(1);
        assertThat(sectionPosition(section)).isEqualTo(2);
    }

    @Test
    void reorderSectionsQueuedBehindAPublishIsRefusedAndKeepsTheOrder() throws Exception {
        seedStructure();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            assertLocked(queueBehind(this::publishInsideTheHolderTransaction, () -> contentService.reorderSections(
                    owner, course, new ReorderRequest(List.of(section2, section))), pool));
        } finally {
            pool.shutdownNow();
        }

        assertThat(sectionPosition(section)).isEqualTo(1);
        assertThat(sectionPosition(section2)).isEqualTo(2);
    }

    @Test
    void reorderLessonsWaitsForTheCourseLockThenReordersWhenTheCourseIsStillDraft() throws Exception {
        seedStructure();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            queueBehind(this::holdTheCourseRow, () -> contentService.reorderLessons(owner, course, section,
                    new ReorderRequest(List.of(lesson2, lesson))), pool).get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(lessonPosition(lesson2)).isEqualTo(1);
        assertThat(lessonPosition(lesson)).isEqualTo(2);
    }

    @Test
    void reorderLessonsQueuedBehindAPublishIsRefusedAndKeepsTheOrder() throws Exception {
        seedStructure();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            assertLocked(queueBehind(this::publishInsideTheHolderTransaction, () -> contentService.reorderLessons(
                    owner, course, section, new ReorderRequest(List.of(lesson2, lesson))), pool));
        } finally {
            pool.shutdownNow();
        }

        assertThat(lessonPosition(lesson)).isEqualTo(1);
        assertThat(lessonPosition(lesson2)).isEqualTo(2);
    }

    // ------------------------------------------------------------------ positions under concurrency

    @Test
    void concurrentSectionCreatesGetDistinctContiguousPositionsAndNoneFails() {
        seedDraft(false);
        jdbc.update("DELETE FROM sections WHERE id = ?", section); // start from a course with no chapter at all

        List<Outcome<Object>> outcomes = ConcurrentRunner.repeat(5,
                () -> contentService.createSection(owner, course, new CreateSectionRequest("Chapter", null)), TIMEOUT);

        outcomes.forEach(o -> assertThat(o.succeeded()).as("create: %s", o.error()).isTrue());
        assertThat(count("SELECT count(*) FROM sections WHERE course_id = ?", course)).isEqualTo(5);
        assertContiguousPositions("sections", "course_id", course);
    }

    @Test
    void concurrentLessonCreatesInOneChapterGetDistinctContiguousPositionsAndNoneFails() {
        seedDraft(false);

        List<Outcome<Object>> outcomes = ConcurrentRunner.repeat(5,
                () -> contentService.createLesson(owner, course, section, textLesson("Lesson")), TIMEOUT);

        outcomes.forEach(o -> assertThat(o.succeeded()).as("create: %s", o.error()).isTrue());
        assertThat(count("SELECT count(*) FROM lessons WHERE id_section = ?", section)).isEqualTo(5);
        assertContiguousPositions("lessons", "id_section", section);
    }

    private void assertContiguousPositions(String table, String parentColumn, UUID parent) {
        List<Integer> positions = jdbc.queryForList(
                "SELECT position FROM " + table + " WHERE " + parentColumn + " = ? ORDER BY position",
                Integer.class, parent);
        assertThat(positions).isEqualTo(java.util.stream.IntStream.rangeClosed(1, positions.size()).boxed().toList());
    }

    // ------------------------------------------------------------------ locked courses and stored lesson patches

    @Test
    void aHiddenCourseRefusesStructureChangesAndKeepsItsRows() {
        seedDraft(true);
        courseService.changeVisibility(owner, course, CourseStatus.PUBLISHED, 0L);
        courseService.changeVisibility(owner, course, CourseStatus.HIDDEN, 1L);

        assertThatThrownBy(() -> contentService.deleteLesson(owner, course, section, lesson))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("COURSE_CONTENT_LOCKED"));
        assertThatThrownBy(() -> contentService.updateLesson(owner, course, section, lesson,
                new UpdateLessonRequest("Renamed", null, null, null, null)))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("COURSE_CONTENT_LOCKED"));

        assertThat(count("SELECT count(*) FROM lessons WHERE id = ?", lesson)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT title FROM lessons WHERE id = ?", String.class, lesson))
                .isEqualTo("Lesson");
    }

    @Test
    void aMaterialUrlOfExactly500CharactersFitsTheColumnAndIsStored() {
        seedDraft(true);
        String url = "https://example.test/" + "a".repeat(500 - "https://example.test/".length());

        contentService.updateLesson(owner, course, section, lesson,
                new UpdateLessonRequest(null, null, url, null, null));

        assertThat(jdbc.queryForObject("SELECT content_url FROM lessons WHERE id = ?", String.class, lesson))
                .hasSize(500).isEqualTo(url);
    }

    @Test
    void aLessonPatchIsStoredAsMergedAndAnInvalidOneStoresNothing() {
        seedDraft(true);
        jdbc.update("UPDATE lessons SET content = 'notes' WHERE id = ?", lesson);

        // A blank content clears it; the URL and the duration (not sent) stay; the type never changes.
        contentService.updateLesson(owner, course, section, lesson,
                new UpdateLessonRequest("Renamed", null, null, "   ", null));
        assertThat(jdbc.queryForMap("SELECT title, content, content_url, duration_seconds, content_type "
                + "FROM lessons WHERE id = ?", lesson))
                .containsEntry("title", "Renamed").containsEntry("content", null)
                .containsEntry("content_url", "https://example.test/v.mp4")
                .containsEntry("duration_seconds", 60).containsEntry("content_type", "VIDEO");

        // A new URL replaces the old one; a rejected URL leaves the stored one untouched.
        contentService.updateLesson(owner, course, section, lesson,
                new UpdateLessonRequest(null, null, "https://example.test/new.mp4", null, null));
        assertThatThrownBy(() -> contentService.updateLesson(owner, course, section, lesson,
                new UpdateLessonRequest("Never stored", null, "javascript:alert(1)", null, null)))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("VALIDATION_ERROR"));
        assertThatThrownBy(() -> contentService.updateLesson(owner, course, section, lesson,
                new UpdateLessonRequest(null, null, " ", null, null)))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("VALIDATION_ERROR"));

        assertThat(jdbc.queryForMap("SELECT title, content_url FROM lessons WHERE id = ?", lesson))
                .containsEntry("title", "Renamed").containsEntry("content_url", "https://example.test/new.mp4");
    }
}
