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

import com.project.online_platform.course.dto.request.CreateCourseRequest;
import com.project.online_platform.course.dto.request.UpdateCourseRequest;
import com.project.online_platform.course.dto.response.CourseResponse;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.entity.CourseLevel;
import com.project.online_platform.course.service.CategoryService;
import com.project.online_platform.course.service.CourseService;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.support.ConcurrentRunner;

/**
 * Real PostgreSQL: making a category PRIVATE and assigning it to a course are serialised on the category row
 * ({@code FOR UPDATE} for the visibility change, {@code FOR SHARE} for the assignment). Each ordering is forced by
 * keeping one transaction open until the other is seen waiting on the lock, then a randomised run checks that the
 * end state is consistent whichever side wins.
 */
class CourseCategoryLockPostgresTest extends CoursePostgresTestBase {

    @Autowired
    private CourseService courseService;
    @Autowired
    private CategoryService categoryService;

    private static CreateCourseRequest request(String title, UUID categoryId) {
        return new CreateCourseRequest(title, null, null, CourseLevel.BEGINNER, null, null, categoryId);
    }

    private static String codeOf(Throwable error) {
        assertThat(error).isInstanceOf(ApiException.class);
        return ((ApiException) error).getCode();
    }

    private String categoryStatus(UUID categoryId) {
        return jdbc.queryForObject("SELECT status FROM categories WHERE id = ?", String.class, categoryId);
    }

    @Test
    void aCreateThatStartsAfterTheCategoryBecamePrivateIsRefusedAndStoresNothing() throws Exception {
        UUID owner = seedUser();
        UUID category = seedCategory(owner, "PUBLIC");
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<CourseResponse>> create = new AtomicReference<>();
        try {
            // The visibility change holds the category row (FOR UPDATE) and is not committed yet. The create reaches
            // its FOR SHARE read, waits, and after the commit reads the new PRIVATE status.
            holdLockUntilCompetitorWaits(() -> {
                categoryService.changeCategoryVisibility(owner, category, CategoryStatus.PRIVATE);
                create.set(pool.submit(() -> courseService.createCourse(owner, request("Late create", category))));
            }, "for share");

            assertThatThrownBy(() -> create.get().get(TIMEOUT.toSeconds(), TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .satisfies(e -> assertThat(codeOf(e.getCause())).isEqualTo("VALIDATION_ERROR"));
        } finally {
            pool.shutdownNow();
        }

        assertThat(categoryStatus(category)).isEqualTo("PRIVATE");
        assertThat(countCourses("SELECT count(*) FROM courses WHERE category_id = ?", category)).isZero();
    }

    @Test
    void aCreateThatIsInFlightMakesTheVisibilityChangeWaitAndKeepsItsCategory() throws Exception {
        UUID owner = seedUser();
        UUID category = seedCategory(owner, "PUBLIC");
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<?>> change = new AtomicReference<>();
        try {
            // The create holds the category row (FOR SHARE) and is not committed yet, so the visibility change must
            // wait for it instead of slipping a PRIVATE flag between the create's check and its INSERT. Hibernate
            // emits SELECT ... FOR NO KEY UPDATE on PostgreSQL for LockModeType.PESSIMISTIC_WRITE.
            holdLockUntilCompetitorWaits(() -> {
                courseService.createCourse(owner, request("In flight", category));
                change.set(pool.submit(() -> categoryService.changeCategoryVisibility(owner, category, CategoryStatus.PRIVATE)));
            }, "for no key update");

            change.get().get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        // The course was assigned while the category was still PUBLIC and keeps it; the category is PRIVATE now.
        assertThat(categoryStatus(category)).isEqualTo("PRIVATE");
        assertThat(countCourses("SELECT count(*) FROM courses WHERE category_id = ?", category)).isEqualTo(1);
        // From now on nobody can assign it.
        assertThatThrownBy(() -> courseService.createCourse(owner, request("After commit", category)))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("VALIDATION_ERROR"));
        assertThat(countCourses("SELECT count(*) FROM courses WHERE category_id = ?", category)).isEqualTo(1);
    }

    @Test
    void movingACourseIntoACategoryThatBecomesPrivateFirstIsRefusedAndChangesNothing() throws Exception {
        UUID owner = seedUser();
        UUID home = seedCategory(owner, "PUBLIC");
        UUID target = seedCategory(owner, "PUBLIC");
        UUID course = seedCourse(owner, home, "Mover " + UUID.randomUUID(), "mover-" + UUID.randomUUID(), "DRAFT");
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<?>> move = new AtomicReference<>();
        try {
            holdLockUntilCompetitorWaits(() -> {
                categoryService.changeCategoryVisibility(owner, target, CategoryStatus.PRIVATE);
                move.set(pool.submit(() -> courseService.updateCourse(owner, course,
                        new UpdateCourseRequest(null, null, null, null, null, null, target, 0L))));
            }, "for share");

            assertThatThrownBy(() -> move.get().get(TIMEOUT.toSeconds(), TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .satisfies(e -> assertThat(codeOf(e.getCause())).isEqualTo("VALIDATION_ERROR"));
        } finally {
            pool.shutdownNow();
        }

        assertThat(jdbc.queryForObject("SELECT category_id FROM courses WHERE id = ?", UUID.class, course))
                .isEqualTo(home);
        assertThat(versionOf(course)).isZero();
    }

    @Test
    void manyCreatesRacingWithAVisibilityChangeEndInAConsistentState() {
        UUID owner = seedUser();
        UUID category = seedCategory(owner, "PUBLIC");

        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            String title = "Racer " + i + " " + UUID.randomUUID();
            tasks.add(() -> courseService.createCourse(owner, request(title, category)));
        }
        tasks.add(() -> categoryService.changeCategoryVisibility(owner, category, CategoryStatus.PRIVATE));

        List<ConcurrentRunner.Outcome<Object>> outcomes = ConcurrentRunner.run(tasks, TIMEOUT);

        // The change itself always succeeds; every create either succeeded (it got the lock first) or was refused
        // because it saw PRIVATE. Nothing else (deadlock, constraint error) is acceptable.
        assertThat(outcomes.get(6).succeeded()).isTrue();
        long created = outcomes.subList(0, 6).stream().filter(ConcurrentRunner.Outcome::succeeded).count();
        outcomes.subList(0, 6).stream().filter(o -> !o.succeeded())
                .forEach(o -> assertThat(codeOf(o.error())).isEqualTo("VALIDATION_ERROR"));
        assertThat(categoryStatus(category)).isEqualTo("PRIVATE");
        assertThat(countCourses("SELECT count(*) FROM courses WHERE category_id = ?", category)).isEqualTo((int) created);

        // After the PRIVATE commit no further create gets in.
        assertThatThrownBy(() -> courseService.createCourse(owner, request("Too late " + UUID.randomUUID(), category)))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("VALIDATION_ERROR"));
        assertThat(countCourses("SELECT count(*) FROM courses WHERE category_id = ?", category)).isEqualTo((int) created);
    }

    @Test
    void aPatchThatKeepsTheCurrentPrivateCategoryWorksButMovingToAnotherPrivateOneDoesNot() {
        UUID owner = seedUser();
        UUID oldHome = seedCategory(owner, "PUBLIC");
        UUID otherPrivate = seedCategory(owner, "PRIVATE");
        UUID course = seedCourse(owner, oldHome, "Keeper " + UUID.randomUUID(), "keeper-" + UUID.randomUUID(), "DRAFT");
        categoryService.changeCategoryVisibility(owner, oldHome, CategoryStatus.PRIVATE);

        // The editor sends back the category id it loaded; the category has since become PRIVATE.
        CourseResponse renamed = courseService.updateCourse(owner, course,
                new UpdateCourseRequest("Renamed", null, null, null, null, null, oldHome, 0L));
        assertThat(renamed.title()).isEqualTo("Renamed");
        assertThat(renamed.categoryId()).isEqualTo(oldHome);
        assertThat(renamed.version()).isEqualTo(1);

        assertThatThrownBy(() -> courseService.updateCourse(owner, course,
                new UpdateCourseRequest(null, null, null, null, null, null, otherPrivate, 1L)))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("VALIDATION_ERROR"));
        assertThat(jdbc.queryForObject("SELECT category_id FROM courses WHERE id = ?", UUID.class, course))
                .isEqualTo(oldHome);
    }
}
