package com.project.online_platform.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import com.project.online_platform.course.dto.request.AddCourseTeamMemberRequest;
import com.project.online_platform.course.dto.request.UpdateCourseTeamMemberRequest;
import com.project.online_platform.course.dto.response.CourseTeamMemberResponse;
import com.project.online_platform.course.service.CourseTeamService;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.support.ConcurrentRunner;
import com.project.online_platform.support.ConcurrentRunner.Outcome;

/**
 * Real PostgreSQL: adding a teaching assistant locks the course row, so "count the members, then insert" cannot be
 * overtaken by another add, and the target account is checked through the real {@code UserApi}. The team limit is
 * lowered to 2 for this class only, which gives a course with exactly one free place after one seeded assistant.
 */
@TestPropertySource(properties = "app.course.team.max-members=2")
class CourseTeamPostgresTest extends CoursePostgresTestBase {

    /** Hibernate's PESSIMISTIC_WRITE on PostgreSQL; the fragment identifies the competitor blocked on the course row. */
    private static final String COURSE_LOCK_STATEMENT = "for no key update";

    @Autowired
    private CourseTeamService teamService;

    private UUID owner;
    private UUID course;

    private void seedCourseWithOneAssistant() {
        owner = seedUser();
        UUID category = seedCategory(owner, "PUBLIC");
        course = seedCourse(owner, category, "Team " + UUID.randomUUID(), "team-" + UUID.randomUUID(), "DRAFT");
        UUID first = seedUser();
        insertMember(first);
    }

    private void insertMember(UUID user) {
        jdbc.update("INSERT INTO course_team_members (id, course_id, user_id, can_grade, added_by, added_at, "
                + "updated_at) VALUES (?, ?, ?, false, ?, now(), now())", UUID.randomUUID(), course, user, owner);
    }

    private int storedMembers() {
        return jdbc.queryForObject("SELECT count(*) FROM course_team_members WHERE course_id = ?", Integer.class,
                course);
    }

    private static String codeOf(Throwable error) {
        assertThat(error).isInstanceOf(ApiException.class);
        return ((ApiException) error).getCode();
    }

    @Test
    void threeAddsAtOnceWithOneFreePlaceLetExactlyOneWinAndEveryCounterAgrees() {
        seedCourseWithOneAssistant();
        List<Callable<CourseTeamMemberResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            UUID candidate = seedUser();
            tasks.add(() -> teamService.add(owner, course, new AddCourseTeamMemberRequest(candidate, null, null, false)));
        }

        List<Outcome<CourseTeamMemberResponse>> outcomes = ConcurrentRunner.run(tasks, TIMEOUT);

        assertThat(outcomes.stream().filter(Outcome::succeeded).count()).isEqualTo(1);
        outcomes.stream().filter(o -> !o.succeeded())
                .forEach(o -> assertThat(codeOf(o.error())).isEqualTo("COURSE_TEAM_LIMIT_REACHED"));
        // The stored rows, the service listing and the limit all say the same: 2 of 2 places are used.
        assertThat(storedMembers()).isEqualTo(2);
        assertThat(teamService.list(owner, course).members()).hasSize(2);
    }

    @Test
    void anAddQueuedBehindAnotherAddSeesTheFilledTeamAndIsRefused() throws Exception {
        seedCourseWithOneAssistant();
        UUID winner = seedUser();
        UUID late = seedUser();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<?>> lateAdd = new AtomicReference<>();
        try {
            // The first add holds the course row and is not committed yet (the team is now full inside that
            // transaction). The second add waits for the row and, after the commit, counts the committed members.
            holdLockUntilCompetitorWaits(() -> {
                teamService.add(owner, course, new AddCourseTeamMemberRequest(winner, null, null, false));
                lateAdd.set(pool.submit(() -> teamService.add(owner, course,
                        new AddCourseTeamMemberRequest(late, null, null, false))));
            }, COURSE_LOCK_STATEMENT);

            assertThatThrownBy(() -> lateAdd.get().get(TIMEOUT.toSeconds(), TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .satisfies(e -> assertThat(codeOf(e.getCause())).isEqualTo("COURSE_TEAM_LIMIT_REACHED"));
        } finally {
            pool.shutdownNow();
        }

        assertThat(storedMembers()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM course_team_members WHERE user_id = ?", Integer.class,
                late)).isZero();
    }

    @Test
    void aRemoveAndAnAddQueueBehindEachOtherSoAFreedPlaceIsNotCountedTwice() throws Exception {
        seedCourseWithOneAssistant();
        UUID existing = jdbc.queryForObject("SELECT user_id FROM course_team_members WHERE course_id = ?", UUID.class,
                course);
        UUID candidate = seedUser();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<?>> removal = new AtomicReference<>();
        try {
            // The add holds the course lock (the team is full afterwards). The removal must wait for it, which
            // proves remove() takes the same row lock instead of racing with the count of add().
            holdLockUntilCompetitorWaits(() -> {
                teamService.add(owner, course, new AddCourseTeamMemberRequest(candidate, null, null, false));
                removal.set(pool.submit(() -> teamService.remove(owner, course, existing)));
            }, COURSE_LOCK_STATEMENT);

            removal.get().get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(storedMembers()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT user_id FROM course_team_members WHERE course_id = ?", UUID.class,
                course)).isEqualTo(candidate);
    }

    private UUID existingAssistant() {
        return jdbc.queryForObject("SELECT user_id FROM course_team_members WHERE course_id = ?", UUID.class,
                course);
    }

    private boolean canGrade(UUID user) {
        return jdbc.queryForObject("SELECT can_grade FROM course_team_members WHERE course_id = ? AND user_id = ?",
                Boolean.class, course, user);
    }

    @Test
    void updateGradingWaitsForTheCourseLockThenAppliesWhenTheAssistantIsStillThere() throws Exception {
        seedCourseWithOneAssistant();
        UUID assistant = existingAssistant();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<?>> grading = new AtomicReference<>();
        try {
            // The holder only sits on the course row (as an add or a remove in flight would). The grading change
            // must be seen waiting for it, and must still apply once the lock is released.
            holdLockUntilCompetitorWaits(() -> {
                jdbc.queryForObject("SELECT id FROM courses WHERE id = ? FOR NO KEY UPDATE", UUID.class, course);
                grading.set(pool.submit(() -> teamService.updateGrading(owner, course, assistant,
                        new UpdateCourseTeamMemberRequest(true))));
            }, COURSE_LOCK_STATEMENT);

            grading.get().get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(canGrade(assistant)).isTrue();
    }

    @Test
    void updateGradingQueuedBehindARemoveSeesTheMemberGoneAndIsRefused() throws Exception {
        seedCourseWithOneAssistant();
        UUID assistant = existingAssistant();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<?>> grading = new AtomicReference<>();
        try {
            // The removal is not committed yet; the grading change reads the committed state after the lock moves
            // on, so it cannot "update" a member that no longer exists.
            holdLockUntilCompetitorWaits(() -> {
                teamService.remove(owner, course, assistant);
                grading.set(pool.submit(() -> teamService.updateGrading(owner, course, assistant,
                        new UpdateCourseTeamMemberRequest(true))));
            }, COURSE_LOCK_STATEMENT);

            assertThatThrownBy(() -> grading.get().get(TIMEOUT.toSeconds(), TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .satisfies(e -> assertThat(codeOf(e.getCause())).isEqualTo("COURSE_TEAM_MEMBER_NOT_FOUND"));
        } finally {
            pool.shutdownNow();
        }

        assertThat(storedMembers()).isZero();
    }

    @Test
    void anActiveAccountIsAddedThroughTheRealUserApi() {
        seedCourseWithOneAssistant();
        UUID candidate = seedUser();

        CourseTeamMemberResponse added = teamService.add(owner, course, new AddCourseTeamMemberRequest(candidate, null, null, true));

        assertThat(added.userId()).isEqualTo(candidate);
        assertThat(storedMembers()).isEqualTo(2);
    }

    @Test
    void aLockedASoftDeletedAndAnUnknownAccountAreRejectedAndNothingIsStored() {
        seedCourseWithOneAssistant();
        UUID locked = seedUser();
        jdbc.update("UPDATE users SET status = 'LOCKED' WHERE id = ?", locked);
        UUID deleted = seedUser();
        jdbc.update("UPDATE users SET deleted_at = now() WHERE id = ?", deleted);
        UUID unknown = UUID.randomUUID();

        for (UUID target : List.of(locked, deleted, unknown)) {
            assertThatThrownBy(() -> teamService.add(owner, course, new AddCourseTeamMemberRequest(target, null, null, false)))
                    .satisfies(e -> {
                        assertThat(codeOf(e)).isEqualTo("TEAM_USER_NOT_AVAILABLE");
                        assertThat(((ApiException) e).getStatus().value()).isEqualTo(400);
                    });
        }

        assertThat(storedMembers()).isEqualTo(1);
    }
}
