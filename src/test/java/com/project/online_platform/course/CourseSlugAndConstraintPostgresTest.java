package com.project.online_platform.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.project.online_platform.course.dto.request.AddCourseTeamMemberRequest;
import com.project.online_platform.course.dto.request.CreateCategoryRequest;
import com.project.online_platform.course.dto.request.CreateCourseRequest;
import com.project.online_platform.course.dto.response.CourseResponse;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.entity.CourseLevel;
import com.project.online_platform.course.service.CategoryService;
import com.project.online_platform.course.service.CourseService;
import com.project.online_platform.course.service.CourseTeamService;
import com.project.online_platform.course.utils.SlugUtils;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.support.ConcurrentRunner;

/**
 * Real PostgreSQL: the unique-constraint races of slugs and team members, and proof that a failed create leaves no
 * half-written row. The mapping from a constraint name to a business error only means something against the
 * messages the real driver produces, so it is checked here and not only with mocks.
 */
class CourseSlugAndConstraintPostgresTest extends CoursePostgresTestBase {

    @Autowired
    private CourseService courseService;
    @Autowired
    private CategoryService categoryService;
    @Autowired
    private CourseTeamService teamService;

    private static CreateCourseRequest request(String title, UUID categoryId) {
        return new CreateCourseRequest(title, null, null, CourseLevel.BEGINNER, null, null, categoryId);
    }

    private static String codeOf(Throwable error) {
        assertThat(error).isInstanceOf(ApiException.class);
        return ((ApiException) error).getCode();
    }

    @Test
    void twoCreatesWithTheSameTitleEndAsTwoSlugsOrAClearSlugConflict() {
        UUID owner = seedUser();
        UUID category = seedCategory(owner, "PUBLIC");

        // Several rounds with fresh titles: a single race may not collide, so give it more chances to.
        for (int round = 0; round < 5; round++) {
            String title = "Slug race " + UUID.randomUUID();

            List<ConcurrentRunner.Outcome<CourseResponse>> outcomes = ConcurrentRunner.repeat(2,
                    () -> courseService.createCourse(owner, request(title, category)), TIMEOUT);

            List<CourseResponse> created = outcomes.stream().filter(ConcurrentRunner.Outcome::succeeded)
                    .map(ConcurrentRunner.Outcome::value).toList();
            outcomes.stream().filter(o -> !o.succeeded())
                    .forEach(o -> assertThat(codeOf(o.error())).as("the only accepted failure").isEqualTo("SLUG_CONFLICT"));
            assertThat(created).as("at least one request wins").isNotEmpty();

            // Assert on what is stored: one row per success, with distinct slugs, and nothing half-written.
            List<String> slugs = jdbc.queryForList("SELECT slug FROM courses WHERE title = ?", String.class, title);
            assertThat(slugs).hasSize(created.size()).doesNotHaveDuplicates();
        }
    }

    @Test
    void aSlugTakenByAnUncommittedInsertGivesSlugConflictAndLeavesNoRow() throws Exception {
        UUID owner = seedUser();
        UUID category = seedCategory(owner, "PUBLIC");
        String title = "Forced slug " + UUID.randomUUID();
        String slug = SlugUtils.slugify(title);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<CourseResponse>> worker = new AtomicReference<>();
        try {
            // The occupant row is inserted but not committed, so the worker's existsBySlug does not see it, picks the
            // same slug, and its INSERT then waits on the unique index until the occupant commits.
            holdLockUntilCompetitorWaits(() -> {
                insertCourse(jdbc, UUID.randomUUID(), owner, category, "Occupant", slug, "DRAFT");
                worker.set(pool.submit(() -> courseService.createCourse(owner, request(title, category))));
            }, "insert into courses");

            assertThatThrownBy(() -> worker.get().get(TIMEOUT.toSeconds(), TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .satisfies(e -> assertThat(codeOf(e.getCause())).isEqualTo("SLUG_CONFLICT"));
        } finally {
            pool.shutdownNow();
        }

        // Rollback: the failed request left no course behind, and only the occupant holds the slug.
        assertThat(countCourses("SELECT count(*) FROM courses WHERE title = ?", title)).isZero();
        assertThat(countCourses("SELECT count(*) FROM courses WHERE slug = ?", slug)).isEqualTo(1);

        // The service is healthy afterwards: a new request skips the taken slug with the usual suffix.
        CourseResponse retry = courseService.createCourse(owner, request(title, category));
        assertThat(retry.slug()).isEqualTo(slug + "-2");
    }

    @Test
    void aCategorySlugTakenByAnUncommittedInsertGivesSlugConflictAndLeavesNoRow() throws Exception {
        UUID admin = seedUser();
        String title = "Forced category " + UUID.randomUUID();
        String slug = SlugUtils.slugify(title);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<?>> worker = new AtomicReference<>();
        try {
            holdLockUntilCompetitorWaits(() -> {
                jdbc.update("INSERT INTO categories (id, title, status, slug, created_at, created_by) "
                                + "VALUES (?, 'Occupant', 'PUBLIC', ?, ?, ?)",
                        UUID.randomUUID(), slug, OffsetDateTime.now(), admin);
                worker.set(pool.submit(() -> categoryService.createCategory(admin,
                        new CreateCategoryRequest(title, "d", CategoryStatus.PUBLIC))));
            }, "insert into categories");

            assertThatThrownBy(() -> worker.get().get(TIMEOUT.toSeconds(), TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .satisfies(e -> assertThat(codeOf(e.getCause())).isEqualTo("SLUG_CONFLICT"));
        } finally {
            pool.shutdownNow();
        }

        assertThat(countCourses("SELECT count(*) FROM categories WHERE title = ?", title)).isZero();
        assertThat(countCourses("SELECT count(*) FROM categories WHERE slug = ?", slug)).isEqualTo(1);
    }

    @Test
    void aTeamMemberInsertedByAnotherTransactionGivesCourseTeamMemberExists() throws Exception {
        UUID owner = seedUser();
        UUID assistant = seedUser();
        UUID category = seedCategory(owner, "PUBLIC");
        UUID course = seedCourse(owner, category, "Team race " + UUID.randomUUID(), "team-race-" + UUID.randomUUID(),
                "DRAFT");
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<?>> worker = new AtomicReference<>();
        try {
            // Empty fragment: any session waiting on a lock counts. The worker waits on the unique index of the
            // team table today; once the course row is locked first it waits on that lock, and the duplicate is
            // then caught by the existence check. Either way the client must see COURSE_TEAM_MEMBER_EXISTS.
            holdLockUntilCompetitorWaits(() -> {
                OffsetDateTime now = OffsetDateTime.now();
                jdbc.update("INSERT INTO course_team_members (id, course_id, user_id, can_grade, added_by, added_at, "
                                + "updated_at) VALUES (?, ?, ?, FALSE, ?, ?, ?)",
                        UUID.randomUUID(), course, assistant, owner, now, now);
                worker.set(pool.submit(() -> teamService.add(owner, course,
                        new AddCourseTeamMemberRequest(assistant, null, null, false))));
            }, "");

            assertThatThrownBy(() -> worker.get().get(TIMEOUT.toSeconds(), TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .satisfies(e -> assertThat(codeOf(e.getCause())).isEqualTo("COURSE_TEAM_MEMBER_EXISTS"));
        } finally {
            pool.shutdownNow();
        }

        assertThat(countCourses("SELECT count(*) FROM course_team_members WHERE course_id = ? AND user_id = ?",
                course, assistant)).isEqualTo(1);
    }

    /**
     * Changed on purpose with the account check of {@code CourseTeamService.add}: an unknown user used to reach the
     * INSERT and fail on {@code fk_course_team_user}; it is now refused earlier with a 400 and a stable code. The
     * rule "a foreign key failure is never reported as a duplicate member" is still covered, with a mocked
     * repository, by {@code CourseTeamServiceTest}; on a real database it can only happen if the account is
     * deleted between the check and the insert.
     */
    @Test
    void anUnknownUserIsRefusedByTheAccountCheckBeforeTheForeignKeyCanFail() {
        UUID owner = seedUser();
        UUID category = seedCategory(owner, "PUBLIC");
        UUID course = seedCourse(owner, category, "Team fk " + UUID.randomUUID(), "team-fk-" + UUID.randomUUID(),
                "DRAFT");
        UUID nobody = UUID.randomUUID(); // no such user

        assertThatThrownBy(() -> teamService.add(owner, course, new AddCourseTeamMemberRequest(nobody, null, null, false)))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("TEAM_USER_NOT_AVAILABLE"));

        assertThat(countCourses("SELECT count(*) FROM course_team_members WHERE course_id = ?", course)).isZero();
    }
}
