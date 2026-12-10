package com.project.online_platform.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.project.online_platform.course.dto.request.UpdateCourseRequest;
import com.project.online_platform.course.dto.response.CourseResponse;
import com.project.online_platform.course.entity.CourseLevel;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.service.CourseService;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.support.ConcurrentRunner;

/**
 * Real PostgreSQL: the course row lock plus the version column make metadata and visibility changes safe against a
 * stale form and against two simultaneous requests. Asserts on what is stored (version, title, status), not only on
 * what each call returned.
 */
class CourseVersionPostgresTest extends CoursePostgresTestBase {

    @Autowired
    private CourseService courseService;

    private UUID owner;
    private UUID course;

    /** Creates a DRAFT course (version 0 from the column default) owned by a fresh user. */
    private void seedDraft() {
        owner = seedUser();
        UUID category = seedCategory(owner, "PUBLIC");
        course = seedCourse(owner, category, "Versioned " + UUID.randomUUID(), "versioned-" + UUID.randomUUID(),
                "DRAFT");
    }

    private static UpdateCourseRequest rename(String title, Long expectedVersion) {
        return new UpdateCourseRequest(title, null, null, null, null, null, null, expectedVersion);
    }

    private static String codeOf(Throwable error) {
        assertThat(error).isInstanceOf(ApiException.class);
        return ((ApiException) error).getCode();
    }

    private String titleOf(UUID courseId) {
        return jdbc.queryForObject("SELECT title FROM courses WHERE id = ?", String.class, courseId);
    }

    @Test
    void aNewCourseStartsAtVersionZeroAndNotHiddenByAnAdministrator() {
        seedDraft();

        CourseResponse response = courseService.getCourse(owner, course);

        assertThat(response.version()).isZero();
        assertThat(response.hiddenByAdmin()).isFalse();
    }

    @Test
    void twoPatchesFromTheSameVersionLetExactlyOneWin() {
        seedDraft();

        List<Callable<CourseResponse>> tasks = List.of(
                () -> courseService.updateCourse(owner, course, rename("Edit A", 0L)),
                () -> courseService.updateCourse(owner, course, rename("Edit B", 0L)));
        List<ConcurrentRunner.Outcome<CourseResponse>> outcomes = ConcurrentRunner.run(tasks, TIMEOUT);

        long wins = outcomes.stream().filter(ConcurrentRunner.Outcome::succeeded).count();
        assertThat(wins).isEqualTo(1);
        ConcurrentRunner.Outcome<CourseResponse> loser = outcomes.stream().filter(o -> !o.succeeded())
                .findFirst().orElseThrow();
        assertThat(codeOf(loser.error())).isEqualTo("COURSE_VERSION_CONFLICT");
        // The stored course is exactly the winner's edit, at version 1.
        ConcurrentRunner.Outcome<CourseResponse> winner = outcomes.stream().filter(ConcurrentRunner.Outcome::succeeded)
                .findFirst().orElseThrow();
        assertThat(titleOf(course)).isEqualTo(winner.value().title());
        assertThat(versionOf(course)).isEqualTo(1);
        assertThat(winner.value().version()).isEqualTo(1);
    }

    @Test
    void aPatchAndAVisibilityChangeFromTheSameVersionLetExactlyOneWin() {
        seedDraft();
        seedPublishableContent(course);

        List<Callable<CourseResponse>> tasks = List.of(
                () -> courseService.updateCourse(owner, course, rename("Edit while publishing", 0L)),
                () -> courseService.changeVisibility(owner, course, CourseStatus.PUBLISHED, 0L));
        List<ConcurrentRunner.Outcome<CourseResponse>> outcomes = ConcurrentRunner.run(tasks, TIMEOUT);

        assertThat(outcomes.stream().filter(ConcurrentRunner.Outcome::succeeded).count()).isEqualTo(1);
        outcomes.stream().filter(o -> !o.succeeded())
                .forEach(o -> assertThat(codeOf(o.error())).isEqualTo("COURSE_VERSION_CONFLICT"));
        assertThat(versionOf(course)).isEqualTo(1);
    }

    @Test
    void aFormLoadedBeforeAnotherEditIsRejectedWhenItIsSentLate() {
        seedDraft();
        courseService.updateCourse(owner, course, rename("Fresh edit", 0L)); // the stored version is now 1

        assertThatThrownBy(() -> courseService.updateCourse(owner, course, rename("Stale edit", 0L)))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("COURSE_VERSION_CONFLICT"));

        assertThat(titleOf(course)).isEqualTo("Fresh edit");
        assertThat(versionOf(course)).isEqualTo(1);
    }

    @Test
    void theVersionGoesUpByOneForEveryRealUpdateAndStaysForAnUpdateThatChangesNothing() {
        seedDraft();

        CourseResponse first = courseService.updateCourse(owner, course, rename("Title one", 0L));
        assertThat(first.version()).as("response carries the stored version").isEqualTo(1);
        assertThat(versionOf(course)).isEqualTo(1);
        Timestamp updatedAt = jdbc.queryForObject("SELECT updated_at FROM courses WHERE id = ?", Timestamp.class, course);

        // Same title again: nothing is dirty, so no UPDATE statement, no version bump, no updated_at change.
        CourseResponse same = courseService.updateCourse(owner, course, rename("Title one", 1L));
        assertThat(same.version()).isEqualTo(1);
        // A request that sends no field at all is a no-op too.
        CourseResponse empty = courseService.updateCourse(owner, course,
                new UpdateCourseRequest(null, null, null, null, null, null, null, 1L));
        assertThat(empty.version()).isEqualTo(1);
        assertThat(versionOf(course)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT updated_at FROM courses WHERE id = ?", Timestamp.class, course))
                .isEqualTo(updatedAt);

        CourseResponse second = courseService.updateCourse(owner, course,
                new UpdateCourseRequest(null, null, null, CourseLevel.ADVANCED, null, null, null, 1L));
        assertThat(second.version()).isEqualTo(2);
        assertThat(versionOf(course)).isEqualTo(2);
    }

    @Test
    void publishingAndHidingAreVersionedChangesAndASameStateRequestIsANoOp() {
        seedDraft();
        seedPublishableContent(course);

        CourseResponse published = courseService.changeVisibility(owner, course, CourseStatus.PUBLISHED, 0L);
        assertThat(published.status()).isEqualTo(CourseStatus.PUBLISHED);
        assertThat(published.version()).isEqualTo(1);

        assertThatThrownBy(() -> courseService.changeVisibility(owner, course, CourseStatus.HIDDEN, 0L))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("COURSE_VERSION_CONFLICT"));
        assertThat(jdbc.queryForObject("SELECT status FROM courses WHERE id = ?", String.class, course))
                .isEqualTo("PUBLISHED");

        CourseResponse same = courseService.changeVisibility(owner, course, CourseStatus.PUBLISHED, 1L);
        assertThat(same.version()).isEqualTo(1);

        CourseResponse hidden = courseService.changeVisibility(owner, course, CourseStatus.HIDDEN, 1L);
        assertThat(hidden.version()).isEqualTo(2);
        assertThat(versionOf(course)).isEqualTo(2);
    }

    @Test
    void anAdministratorHideStopsTheOwnerFromRestoringTheCourse() {
        seedDraft();
        seedPublishableContent(course);
        jdbc.update("UPDATE courses SET status = 'HIDDEN', hidden_by_admin = TRUE WHERE id = ?", course);

        assertThat(courseService.getCourse(owner, course).hiddenByAdmin()).isTrue();
        assertThatThrownBy(() -> courseService.changeVisibility(owner, course, CourseStatus.PUBLISHED, 0L))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("COURSE_HIDDEN_BY_ADMIN"));

        assertThat(jdbc.queryForObject("SELECT status FROM courses WHERE id = ?", String.class, course))
                .isEqualTo("HIDDEN");
        assertThat(versionOf(course)).isZero();
        // The owner may still send the state the course already has.
        assertThat(courseService.changeVisibility(owner, course, CourseStatus.HIDDEN, 0L).status())
                .isEqualTo(CourseStatus.HIDDEN);
    }

    @Test
    void aFailureAfterFieldsWereChangedRollsEverythingBack() {
        seedDraft();
        String before = titleOf(course);
        UUID unknownCategory = UUID.randomUUID();

        // The title is applied to the entity first; the unknown category then fails the request.
        assertThatThrownBy(() -> courseService.updateCourse(owner, course,
                new UpdateCourseRequest("Half written", null, null, null, null, null, unknownCategory, 0L)))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("CATEGORY_NOT_FOUND"));

        assertThat(titleOf(course)).isEqualTo(before);
        assertThat(versionOf(course)).isZero();
    }

    @Test
    void aStrangerGetsForbiddenEvenWithAStaleVersion() {
        seedDraft();
        UUID stranger = seedUser();

        assertThatThrownBy(() -> courseService.updateCourse(stranger, course, rename("Hijack", 99L)))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("COURSE_FORBIDDEN"));

        assertThat(versionOf(course)).isZero();
    }
}
