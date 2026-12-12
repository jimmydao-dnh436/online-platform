package com.project.online_platform.course.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseTeamMember;
import com.project.online_platform.course.repository.CourseRepository;
import com.project.online_platform.course.repository.CourseTeamMemberRepository;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.shared.security.rbac.AccessPolicy;
import com.project.online_platform.shared.security.rbac.Permission;
import com.project.online_platform.shared.security.rbac.RbacTables;
import com.project.online_platform.shared.security.rbac.RbacTestPolicies;
import com.project.online_platform.shared.security.rbac.RolePermissionRegistry;

/**
 * FR-CRS-13: course access is decided by permission, from the roles the user holds in the course. With the default
 * matrix the observable result is the old "owner only" rule; a custom matrix proves the decision really comes from
 * the permission table and not from a hard-coded owner test.
 */
class CourseAccessTest {

    private final CourseRepository courses = mock(CourseRepository.class);
    private final CourseTeamMemberRepository teamMembers = mock(CourseTeamMemberRepository.class);
    private final CourseAccess access = new CourseAccess(courses, teamMembers, RbacTestPolicies.seededPolicy());

    private final UUID owner = UUID.randomUUID();
    private final UUID assistant = UUID.randomUUID();
    private final UUID stranger = UUID.randomUUID();
    private final Course course = new Course();

    CourseAccessTest() {
        course.setId(UUID.randomUUID());
        course.setInstructorId(owner);
        when(courses.findById(course.getId())).thenReturn(Optional.of(course));
        when(courses.findByIdForUpdate(course.getId())).thenReturn(Optional.of(course));
        when(teamMembers.findByCourseIdAndUserId(course.getId(), assistant))
                .thenReturn(Optional.of(new CourseTeamMember(course.getId(), assistant, true, owner)));
    }

    private static String codeOf(Executable call) {
        return assertThrows(ApiException.class, call).getCode();
    }

    @ParameterizedTest
    @EnumSource(value = Permission.class, names = { "COURSE_UPDATE", "COURSE_CONTENT_UPDATE", "COURSE_VISIBILITY",
            "COURSE_TEAM_MANAGE" })
    void theOwnerHoldsEveryCoursePermissionTheModuleAsksFor(Permission permission) {
        assertSame(course, access.requirePermission(course.getId(), owner, permission));
        assertSame(course, access.requirePermissionForUpdate(course.getId(), owner, permission));
    }

    @ParameterizedTest
    @EnumSource(value = Permission.class, names = { "COURSE_UPDATE", "COURSE_CONTENT_UPDATE", "COURSE_VISIBILITY",
            "COURSE_TEAM_MANAGE" })
    void aTeachingAssistantAndAStrangerAreForbiddenEvenWithTheGradingFlagOn(Permission permission) {
        UUID id = course.getId();

        assertEquals("COURSE_FORBIDDEN", codeOf(() -> access.requirePermission(id, assistant, permission)));
        assertEquals("COURSE_FORBIDDEN", codeOf(() -> access.requirePermissionForUpdate(id, assistant, permission)));
        assertEquals("COURSE_FORBIDDEN", codeOf(() -> access.requirePermission(id, stranger, permission)));
        assertEquals("COURSE_FORBIDDEN", codeOf(() -> access.requirePermissionForUpdate(id, stranger, permission)));
    }

    @Test
    void theForbiddenMessageDoesNotClaimThatOnlyTheOwnerMayActBecauseAssistantsHoldSomePermissions() {
        ApiException error = assertThrows(ApiException.class,
                () -> access.requirePermission(course.getId(), assistant, Permission.COURSE_UPDATE));

        assertEquals("COURSE_FORBIDDEN", error.getCode());
        assertEquals("You do not have permission to do this in this course", error.getMessage());
    }

    @Test
    void anUnknownCourseIsNotFoundBeforeAnyPermissionIsConsidered() {
        UUID missing = UUID.randomUUID();
        when(courses.findById(missing)).thenReturn(Optional.empty());
        when(courses.findByIdForUpdate(missing)).thenReturn(Optional.empty());

        assertEquals("COURSE_NOT_FOUND", codeOf(() -> access.requirePermission(missing, owner,
                Permission.COURSE_UPDATE)));
        assertEquals("COURSE_NOT_FOUND", codeOf(() -> access.requirePermissionForUpdate(missing, owner,
                Permission.COURSE_UPDATE)));
    }

    @Test
    void thePlainVariantReadsWithoutALockAndTheForUpdateVariantLocks() {
        access.requirePermission(course.getId(), owner, Permission.COURSE_UPDATE);
        verify(courses).findById(course.getId());
        verify(courses, never()).findByIdForUpdate(course.getId());

        access.requirePermissionForUpdate(course.getId(), owner, Permission.COURSE_UPDATE);
        verify(courses).findByIdForUpdate(course.getId());
    }

    @Test
    void theOwnerIsRecognisedFromTheLoadedRowWithoutALookupInTheTeamTable() {
        access.requirePermissionForUpdate(course.getId(), owner, Permission.COURSE_TEAM_MANAGE);

        verify(teamMembers, never()).findByCourseIdAndUserId(course.getId(), owner);
    }

    @Test
    void theDecisionFollowsThePermissionMatrixNotAHardCodedOwnerTest() {
        // A matrix in which INSTRUCTOR may also edit content: the assistant now passes and the stranger still does not.
        RbacTables defaults = RbacTestPolicies.seededTables();
        List<RbacTables.Grant> grants = new ArrayList<>(defaults.grants());
        grants.add(new RbacTables.Grant("INSTRUCTOR", Permission.COURSE_CONTENT_UPDATE.code()));
        AccessPolicy widened = new AccessPolicy(RolePermissionRegistry
                .fromTables(new RbacTables(defaults.roles(), defaults.permissions(), grants)));
        CourseAccess widenedAccess = new CourseAccess(courses, teamMembers, widened);

        assertSame(course, widenedAccess.requirePermissionForUpdate(course.getId(), assistant,
                Permission.COURSE_CONTENT_UPDATE));
        assertEquals("COURSE_FORBIDDEN", codeOf(() -> widenedAccess.requirePermissionForUpdate(course.getId(),
                assistant, Permission.COURSE_TEAM_MANAGE)));
        assertEquals("COURSE_FORBIDDEN", codeOf(() -> widenedAccess.requirePermissionForUpdate(course.getId(),
                stranger, Permission.COURSE_CONTENT_UPDATE)));
    }
}
