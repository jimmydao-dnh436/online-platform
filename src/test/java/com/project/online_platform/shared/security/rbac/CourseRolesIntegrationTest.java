package com.project.online_platform.shared.security.rbac;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.support.PostgresIntegrationTest;

/**
 * {@code CourseApi.courseRolesOf} and the three legacy checks reimplemented through {@link AccessPolicy}, against
 * the real adapter and a real database: creator, assistant with and without the grading flag, outsider, and the
 * same user holding different roles in different courses.
 */
class CourseRolesIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private CourseApi courseApi;
    @Autowired
    private AccessPolicy policy;

    private UUID owner;
    private UUID grader;
    private UUID assistant;
    private UUID outsider;
    private UUID categoryId;
    private UUID courseA;
    private UUID courseB;

    @BeforeEach
    void insertFixture() {
        owner = user("owner");
        grader = user("grader");
        assistant = user("assistant");
        outsider = user("outsider");
        categoryId = UUID.randomUUID();
        jdbc.update("INSERT INTO categories (id, title, status, slug, created_at, created_by)"
                + " VALUES (?, 'Rbac test', 'PUBLIC', ?, now(), ?)", categoryId, "rbac-" + categoryId, owner);
        courseA = course(owner, "a");
        // In course B the "owner" of A is only an assistant, and "grader" is the creator.
        courseB = course(grader, "b");
        teamMember(courseA, grader, true);
        teamMember(courseA, assistant, false);
        teamMember(courseB, owner, false);
    }

    @AfterEach
    void deleteFixture() {
        jdbc.update("DELETE FROM course_team_members WHERE course_id IN (?, ?)", courseA, courseB);
        jdbc.update("DELETE FROM courses WHERE id IN (?, ?)", courseA, courseB);
        jdbc.update("DELETE FROM categories WHERE id = ?", categoryId);
        jdbc.update("DELETE FROM users WHERE id IN (?, ?, ?, ?)", owner, grader, assistant, outsider);
    }

    private UUID user(String name) {
        UUID id = UUID.randomUUID();
        String unique = name + "_" + id.toString().substring(0, 8);
        jdbc.update("INSERT INTO users (id, username, email, display_name, password_hash)"
                + " VALUES (?, ?, ?, ?, 'x')", id, unique, unique + "@example.test", name);
        return id;
    }

    private UUID course(UUID instructor, String suffix) {
        UUID id = UUID.randomUUID();
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("INSERT INTO courses (id, category_id, instructor_id, title, slug, level, status, created_at,"
                + " updated_at) VALUES (?, ?, ?, ?, ?, 'BEGINNER', 'DRAFT', ?, ?)",
                id, categoryId, instructor, "Rbac " + suffix, "rbac-" + suffix + "-" + id, now, now);
        return id;
    }

    private void teamMember(UUID courseId, UUID userId, boolean canGrade) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("INSERT INTO course_team_members (id, course_id, user_id, can_grade, added_by, added_at,"
                + " updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), courseId, userId, canGrade, owner, now, now);
    }

    @Test
    void theCreatorIsCourseAdmin() {
        CourseRoles roles = courseApi.courseRolesOf(courseA, owner);

        assertEquals(CourseRoles.courseAdmin(), roles);
        assertTrue(policy.allows(roles, Permission.ASSESSMENT_PUBLISH));
    }

    @Test
    void anAssistantIsInstructorAndCarriesItsOwnGradingFlag() {
        assertEquals(CourseRoles.instructor(true), courseApi.courseRolesOf(courseA, grader));
        assertEquals(CourseRoles.instructor(false), courseApi.courseRolesOf(courseA, assistant));
    }

    @Test
    void aUserWithoutARoleInTheCourseGetsNone() {
        assertEquals(CourseRoles.NONE, courseApi.courseRolesOf(courseA, outsider));
        // An unknown course is the same as no role: the caller decides between 403 and 404.
        assertEquals(CourseRoles.NONE, courseApi.courseRolesOf(UUID.randomUUID(), owner));
    }

    @Test
    void theSameUserHoldsDifferentRolesInDifferentCourses() {
        assertEquals(CourseRoles.courseAdmin(), courseApi.courseRolesOf(courseA, owner));
        assertEquals(CourseRoles.instructor(false), courseApi.courseRolesOf(courseB, owner));
        assertEquals(CourseRoles.courseAdmin(), courseApi.courseRolesOf(courseB, grader));
        assertEquals(CourseRoles.instructor(true), courseApi.courseRolesOf(courseA, grader));
    }

    @Test
    void theThreeLegacyChecksKeepTheirMeaningThroughThePolicy() {
        // canManageCourse: the creator only.
        assertTrue(courseApi.canManageCourse(courseA, owner));
        assertFalse(courseApi.canManageCourse(courseA, grader));
        assertFalse(courseApi.canManageCourse(courseA, assistant));
        assertFalse(courseApi.canManageCourse(courseA, outsider));

        // canGrade: the creator and an assistant with the flag.
        assertTrue(courseApi.canGrade(courseA, owner));
        assertTrue(courseApi.canGrade(courseA, grader));
        assertFalse(courseApi.canGrade(courseA, assistant));
        assertFalse(courseApi.canGrade(courseA, outsider));

        // isCourseTeamMember: creator or any assistant.
        assertTrue(courseApi.isCourseTeamMember(courseA, owner));
        assertTrue(courseApi.isCourseTeamMember(courseA, grader));
        assertTrue(courseApi.isCourseTeamMember(courseA, assistant));
        assertFalse(courseApi.isCourseTeamMember(courseA, outsider));
    }

    @Test
    void theLegacyChecksAreScopedToEachCourse() {
        // Per-course scope: owner of A who is only an assistant in B may not manage or grade B.
        assertFalse(courseApi.canManageCourse(courseB, owner));
        assertFalse(courseApi.canGrade(courseB, owner));
        assertTrue(courseApi.isCourseTeamMember(courseB, owner));
    }
}
