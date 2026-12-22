package com.project.online_platform.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.learning.service.CourseLearnersService;
import com.project.online_platform.learning.service.StudyService;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.shared.security.rbac.AccessPolicy;
import com.project.online_platform.shared.security.rbac.CourseRoles;
import com.project.online_platform.shared.security.rbac.Permission;
import com.project.online_platform.shared.security.rbac.RoleCode;
import com.project.online_platform.shared.security.rbac.RolePermissionRegistry;
import com.project.online_platform.support.PostgresIntegrationTest;

/**
 * Migration V16 and the Learning RBAC wiring on a real PostgreSQL with the real services: after Flyway has run to
 * V16 a teaching assistant of a course can list its learners (UC-LRN-06 keeps "course team"), a stranger and an
 * enrolled learner cannot, and the grant does not turn the assistant into a manager of the course.
 */
class CourseLearnersRbacPostgresTest extends PostgresIntegrationTest {

    private static final PageRequest FIRST_PAGE = PageRequest.of(0, 20);

    @Autowired
    private CourseLearnersService learnersService;
    @Autowired
    private StudyService studyService;
    @Autowired
    private CourseApi courseApi;
    @Autowired
    private AccessPolicy policy;
    @Autowired
    private RolePermissionRegistry registry;

    private UUID owner;
    private UUID assistant;
    private UUID learner;
    private UUID stranger;
    private UUID categoryId;
    private UUID courseId;

    @BeforeEach
    void insertFixture() {
        owner = user("owner");
        assistant = user("assistant");
        learner = user("learner");
        stranger = user("stranger");
        categoryId = UUID.randomUUID();
        jdbc.update("INSERT INTO categories (id, title, status, slug, created_at, created_by)"
                + " VALUES (?, 'Learning rbac test', 'PUBLIC', ?, now(), ?)", categoryId, "lrn-rbac-" + categoryId, owner);
        courseId = UUID.randomUUID();
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("INSERT INTO courses (id, category_id, instructor_id, title, slug, level, status, created_at,"
                + " updated_at) VALUES (?, ?, ?, 'Learning rbac', ?, 'BEGINNER', 'PUBLISHED', ?, ?)",
                courseId, categoryId, owner, "lrn-rbac-" + courseId, now, now);
        jdbc.update("INSERT INTO course_team_members (id, course_id, user_id, can_grade, added_by, added_at,"
                + " updated_at) VALUES (?, ?, ?, false, ?, ?, ?)",
                UUID.randomUUID(), courseId, assistant, owner, now, now);
        jdbc.update("INSERT INTO enrolments (id, user_id, course_id, status, enrolled_at)"
                + " VALUES (?, ?, ?, 'ACTIVE', ?)", UUID.randomUUID(), learner, courseId, now);
    }

    @AfterEach
    void deleteFixture() {
        jdbc.update("DELETE FROM enrolments WHERE course_id = ?", courseId);
        jdbc.update("DELETE FROM course_team_members WHERE course_id = ?", courseId);
        jdbc.update("DELETE FROM courses WHERE id = ?", courseId);
        jdbc.update("DELETE FROM categories WHERE id = ?", categoryId);
        jdbc.update("DELETE FROM users WHERE id IN (?, ?, ?, ?)", owner, assistant, learner, stranger);
    }

    private UUID user(String name) {
        UUID id = UUID.randomUUID();
        String unique = name + "_" + id.toString().substring(0, 8);
        jdbc.update("INSERT INTO users (id, username, email, display_name, password_hash)"
                + " VALUES (?, ?, ?, ?, 'x')", id, unique, unique + "@example.test", name);
        return id;
    }

    // ---- the migration and the registry

    @Test
    void v16AndV21GiveTheTeachingAssistantItsGrantsAndTheRegistryLoadsThem() {
        // V16 grants the learners list, V21 lets the assistant moderate discussion (delete comments).
        assertEquals(List.of("course:content:read", "course:learners:read", "discussion:moderate"), jdbc.queryForList(
                "SELECT permission_code FROM role_permissions WHERE role_code = 'INSTRUCTOR' ORDER BY permission_code",
                String.class));
        assertEquals(Boolean.TRUE, jdbc.queryForObject(
                "SELECT success FROM flyway_schema_history WHERE version = '16'", Boolean.class));
        // 16 grants of V8, one of V16, the two of V21 and the two of V25, minus the grades:publish grant removed
        // by V23.
        assertEquals(20, jdbc.queryForObject("SELECT count(*) FROM role_permissions", Integer.class));

        // The application context started, so the registry accepted the tables; it exposes the grants.
        assertEquals(EnumSet.of(Permission.COURSE_CONTENT_READ, Permission.COURSE_LEARNERS_READ,
                Permission.DISCUSSION_MODERATE), registry.permissionsOf(RoleCode.INSTRUCTOR));
    }

    // ---- the learners list through the real service

    @Test
    void theOwnerAndTheTeachingAssistantListTheLearners() {
        for (UUID caller : List.of(owner, assistant)) {
            var page = learnersService.learners(caller, courseId, null, FIRST_PAGE);

            assertEquals(1, page.getTotalElements());
            assertEquals(learner, page.getContent().get(0).userId());
            assertEquals(EnrolmentStatus.ACTIVE, page.getContent().get(0).status());
        }
    }

    @Test
    void aStrangerAndAnEnrolledLearnerAreRefused() {
        for (UUID caller : List.of(stranger, learner)) {
            ApiException e = assertThrows(ApiException.class,
                    () -> learnersService.learners(caller, courseId, null, FIRST_PAGE));

            assertEquals("NOT_COURSE_TEAM", e.getCode());
        }
    }

    @Test
    void anUnknownCourseIs404() {
        ApiException e = assertThrows(ApiException.class,
                () -> learnersService.learners(owner, UUID.randomUUID(), null, FIRST_PAGE));

        assertEquals("COURSE_NOT_FOUND", e.getCode());
    }

    // ---- the grant must not widen anything else

    @Test
    void theTeachingAssistantStillCannotManageOrGradeTheCourse() {
        assertEquals(CourseRoles.instructor(false), courseApi.courseRolesOf(courseId, assistant));
        assertTrue(courseApi.isCourseTeamMember(courseId, assistant));
        // INSTRUCTOR has no course:update and, with can_grade off, no assessment:grade.
        assertFalse(courseApi.canManageCourse(courseId, assistant));
        assertFalse(courseApi.canGrade(courseId, assistant));
        assertFalse(policy.allows(courseApi.courseRolesOf(courseId, assistant), Permission.COURSE_UPDATE));
        // The owner is unchanged.
        assertTrue(courseApi.canManageCourse(courseId, owner));
    }

    // ---- studying still works through the real permission lookup

    @Test
    void anEnrolledLearnerStillOpensTheOutlineAndANonLearnerStillGetsNotEnrolled() {
        // loadForLearner now also asks learning:study of the STUDENT role; the seed gives it, so nothing changes.
        assertEquals(courseId, studyService.outline(learner, courseId).courseId());

        ApiException e = assertThrows(ApiException.class, () -> studyService.outline(stranger, courseId));
        assertEquals("NOT_ENROLLED", e.getCode());
    }
}
