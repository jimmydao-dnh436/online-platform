package com.project.online_platform.course.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.junit.jupiter.api.function.Executable;
import org.springframework.dao.DataIntegrityViolationException;

import com.project.online_platform.course.CourseEnrolmentCheck;
import com.project.online_platform.course.dto.request.AddCourseTeamMemberRequest;
import com.project.online_platform.course.dto.request.UpdateCourseTeamMemberRequest;
import com.project.online_platform.course.dto.response.CourseTeamMemberResponse;
import com.project.online_platform.course.dto.response.CourseTeamResponse;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseTeamMember;
import com.project.online_platform.course.exception.CourseErrors;
import com.project.online_platform.course.repository.CourseTeamMemberRepository;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.shared.security.rbac.Permission;
import com.project.online_platform.user.UserApi;

/** FR-CRS-14 (proposed UC-CRS-08): the owner manages teaching assistants. */
class CourseTeamServiceTest {

    private final CourseTeamMemberRepository members = mock(CourseTeamMemberRepository.class);
    private final CourseAccess access = mock(CourseAccess.class);
    private final UserApi userApi = mock(UserApi.class);
    private final CourseEnrolmentCheck enrolments = mock(CourseEnrolmentCheck.class);
    private final CourseTeamService service = new CourseTeamService(members, access, userApi, enrolments, 20);

    private final UUID owner = UUID.randomUUID();
    private final UUID courseId = UUID.randomUUID();
    private final UUID assistant = UUID.randomUUID();

    /** Most tests add a normal, active account; the tests about unusable accounts override this. */
    @BeforeEach
    void targetAccountIsActive() {
        when(userApi.isActive(assistant)).thenReturn(true);
    }

    private Course course() {
        Course course = new Course();
        course.setId(courseId);
        course.setInstructorId(owner);
        course.setCreatedAt(Instant.now());
        return course;
    }

    private CourseTeamMember member(boolean canGrade) {
        return new CourseTeamMember(courseId, assistant, canGrade, owner);
    }

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    @Test
    void ownerAddsATeachingAssistantWithGradingOff() {
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_TEAM_MANAGE)).thenReturn(course());
        when(members.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CourseTeamMemberResponse response = service.add(owner, courseId,
                new AddCourseTeamMemberRequest(assistant, null, null, null));

        assertEquals(assistant, response.userId());
        assertFalse(response.canGrade());
        verify(members).saveAndFlush(any());
    }

    @Test
    void nonOwnerCannotAdd() {
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_TEAM_MANAGE)).thenThrow(CourseErrors.forbidden());

        assertCode("COURSE_FORBIDDEN", () -> service.add(owner, courseId,
                new AddCourseTeamMemberRequest(assistant, null, null, null)));
    }

    @Test
    void ownerCannotBeAddedAsAnAssistant() {
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_TEAM_MANAGE)).thenReturn(course());

        assertCode("CANNOT_ADD_OWNER", () -> service.add(owner, courseId,
                new AddCourseTeamMemberRequest(owner, null, null, null)));
    }

    @Test
    void duplicateAssistantIsRejected() {
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_TEAM_MANAGE)).thenReturn(course());
        when(members.existsByCourseIdAndUserId(courseId, assistant)).thenReturn(true);

        assertCode("COURSE_TEAM_MEMBER_EXISTS", () -> service.add(owner, courseId,
                new AddCourseTeamMemberRequest(assistant, null, null, null)));
    }

    @Test
    void teamLimitIsEnforced() {
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_TEAM_MANAGE)).thenReturn(course());
        when(members.countByCourseId(courseId)).thenReturn(20L);

        assertCode("COURSE_TEAM_LIMIT_REACHED", () -> service.add(owner, courseId,
                new AddCourseTeamMemberRequest(assistant, null, null, null)));
    }

    @Test
    void aTeamUniqueKeyRaceIsReportedAsAnExistingMember() {
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_TEAM_MANAGE)).thenReturn(course());
        SQLException driver = new SQLException(
                "duplicate key value violates unique constraint \"uk_course_team_member\"", "23505");
        when(members.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("x",
                new ConstraintViolationException("x", driver, "uk_course_team_member")));

        assertCode("COURSE_TEAM_MEMBER_EXISTS", () -> service.add(owner, courseId,
                new AddCourseTeamMemberRequest(assistant, null, null, null)));
    }

    @Test
    void anotherConstraintFailureWhenAddingIsRethrownAndNotCalledADuplicate() {
        // For example the user row disappeared: a foreign key failure, not a duplicate member.
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_TEAM_MANAGE)).thenReturn(course());
        SQLException driver = new SQLException("violates foreign key constraint \"fk_course_team_user\"", "23503");
        DataIntegrityViolationException foreignKey = new DataIntegrityViolationException("x",
                new ConstraintViolationException("x", driver, "fk_course_team_user"));
        when(members.saveAndFlush(any())).thenThrow(foreignKey);

        assertSame(foreignKey, assertThrows(DataIntegrityViolationException.class, () -> service.add(owner,
                courseId, new AddCourseTeamMemberRequest(assistant, null, null, null))));
    }

    @Test
    void ownerGrantsAndRevokesGrading() {
        CourseTeamMember member = member(false);
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_TEAM_MANAGE)).thenReturn(course());
        when(members.findByCourseIdAndUserId(courseId, assistant)).thenReturn(Optional.of(member));
        when(members.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CourseTeamMemberResponse granted = service.updateGrading(owner, courseId, assistant,
                new UpdateCourseTeamMemberRequest(true));
        assertTrue(granted.canGrade());

        CourseTeamMemberResponse revoked = service.updateGrading(owner, courseId, assistant,
                new UpdateCourseTeamMemberRequest(false));
        assertFalse(revoked.canGrade());
    }

    @Test
    void ownerCannotChangeTheirOwnGradingPermission() {
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_TEAM_MANAGE)).thenReturn(course());

        assertCode("CANNOT_CHANGE_OWNER_PERMISSION", () -> service.updateGrading(owner, courseId, owner,
                new UpdateCourseTeamMemberRequest(false)));
    }

    @Test
    void ownerRemovesAnAssistant() {
        CourseTeamMember member = member(false);
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_TEAM_MANAGE)).thenReturn(course());
        when(members.findByCourseIdAndUserId(courseId, assistant)).thenReturn(Optional.of(member));

        service.remove(owner, courseId, assistant);

        verify(members).delete(member);
    }

    @Test
    void ownerCannotBeRemoved() {
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_TEAM_MANAGE)).thenReturn(course());

        assertCode("CANNOT_REMOVE_OWNER", () -> service.remove(owner, courseId, owner));
    }

    @Test
    void listSeparatesTheOwnerFromTheAssistants() {
        when(access.requirePermission(courseId, owner, Permission.COURSE_TEAM_MANAGE)).thenReturn(course());
        when(members.findByCourseIdOrderByAddedAtAsc(courseId)).thenReturn(List.of(member(true)));

        CourseTeamResponse response = service.list(owner, courseId);

        assertEquals(courseId, response.courseId());
        assertEquals(owner, response.ownerId());
        assertEquals(1, response.members().size());
        assertEquals(assistant, response.members().get(0).userId());
        assertTrue(response.members().get(0).canGrade());
    }

    @Test
    void aLockedOrUnknownAccountIsRejectedWithAStableCodeAndNothingIsSaved() {
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_TEAM_MANAGE)).thenReturn(course());
        // UserApi answers false for a locked, soft-deleted and unknown id alike.
        when(userApi.isActive(assistant)).thenReturn(false);

        ApiException error = assertThrows(ApiException.class, () -> service.add(owner, courseId,
                new AddCourseTeamMemberRequest(assistant, null, null, true)));

        assertEquals("TEAM_USER_NOT_AVAILABLE", error.getCode());
        assertEquals(400, error.getStatus().value());
        verify(members, never()).saveAndFlush(any());
        verify(members, never()).save(any());
    }

    @Test
    void aUserWhoIsEnrolledInTheCourseCannotBecomeItsAssistant() {
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_TEAM_MANAGE)).thenReturn(course());
        when(enrolments.isEnrolled(courseId, assistant)).thenReturn(true);

        assertCode("TEAM_USER_ENROLLED", () -> service.add(owner, courseId,
                new AddCourseTeamMemberRequest(assistant, null, null, true)));

        verify(members, never()).saveAndFlush(any());
    }

    @Test
    void theAccountCheckRunsAfterTheLockAndTheOwnerAndDuplicateChecksButBeforeTheLimitCount() {
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_TEAM_MANAGE)).thenReturn(course());
        when(members.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.add(owner, courseId, new AddCourseTeamMemberRequest(assistant, null, null, null));

        InOrder order = inOrder(access, members, userApi);
        order.verify(access).requirePermissionForUpdate(courseId, owner, Permission.COURSE_TEAM_MANAGE);
        order.verify(members).existsByCourseIdAndUserId(courseId, assistant);
        order.verify(userApi).isActive(assistant);
        order.verify(members).countByCourseId(courseId);
        order.verify(members).saveAndFlush(any());
    }

    @Test
    void anInactiveAccountIsReportedBeforeTheTeamIsFullBecauseItCanNeverBeAdded() {
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_TEAM_MANAGE)).thenReturn(course());
        when(members.countByCourseId(courseId)).thenReturn(20L);
        when(userApi.isActive(assistant)).thenReturn(false);

        assertCode("TEAM_USER_NOT_AVAILABLE", () -> service.add(owner, courseId,
                new AddCourseTeamMemberRequest(assistant, null, null, null)));
    }

    @Test
    void ownerAndDuplicateAreAnsweredWithoutAskingTheUserModule() {
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_TEAM_MANAGE)).thenReturn(course());
        when(members.existsByCourseIdAndUserId(courseId, assistant)).thenReturn(true);

        assertCode("CANNOT_ADD_OWNER", () -> service.add(owner, courseId,
                new AddCourseTeamMemberRequest(owner, null, null, null)));
        assertCode("COURSE_TEAM_MEMBER_EXISTS", () -> service.add(owner, courseId,
                new AddCourseTeamMemberRequest(assistant, null, null, null)));

        verifyNoInteractions(userApi);
    }

    @Test
    void everyTeamWriteTakesTheCourseLockAndTheTeamPermission() {
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_TEAM_MANAGE)).thenReturn(course());
        when(members.findByCourseIdAndUserId(courseId, assistant)).thenReturn(Optional.of(member(false)));
        when(members.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(members.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.add(owner, courseId, new AddCourseTeamMemberRequest(assistant, null, null, null));
        service.updateGrading(owner, courseId, assistant, new UpdateCourseTeamMemberRequest(true));
        service.remove(owner, courseId, assistant);

        verify(access, org.mockito.Mockito.times(3)).requirePermissionForUpdate(courseId, owner,
                Permission.COURSE_TEAM_MANAGE);
        verify(access, never()).requirePermission(any(), any(), any());
    }
}
