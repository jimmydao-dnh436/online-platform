package com.project.online_platform.shared.security.rbac;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.shared.error.ApiException;

/**
 * The default {@code CourseApi.courseRolesOf}, used by implementations that only define the three older boolean checks
 * (such as test stubs or {@code DemoCourseApi}), while {@code UnavailableCourseApi} continues to propagate its
 * {@code 503 FEATURE_NOT_READY} failure through {@code canManageCourse}.
 */
class CourseApiDefaultRolesTest {

    private final CourseApi api = mock(CourseApi.class);
    private final UUID courseId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    CourseApiDefaultRolesTest() {
        doCallRealMethod().when(api).courseRolesOf(any(), any());
    }

    @Test
    void anOwnerIsCourseAdmin() {
        when(api.canManageCourse(courseId, userId)).thenReturn(true);

        assertEquals(CourseRoles.courseAdmin(), api.courseRolesOf(courseId, userId));
    }

    @Test
    void anAssistantIsInstructorWithTheGradingFlagFromCanGrade() {
        when(api.isCourseTeamMember(courseId, userId)).thenReturn(true);
        when(api.canGrade(courseId, userId)).thenReturn(true);

        assertEquals(CourseRoles.instructor(true), api.courseRolesOf(courseId, userId));
    }

    @Test
    void anAssistantWithoutTheFlagIsInstructorWithoutGrading() {
        when(api.isCourseTeamMember(courseId, userId)).thenReturn(true);

        assertEquals(CourseRoles.instructor(false), api.courseRolesOf(courseId, userId));
    }

    @Test
    void anybodyElseHasNoRole() {
        assertEquals(CourseRoles.NONE, api.courseRolesOf(courseId, userId));
    }

    @Test
    void nullIdentifiersReturnNoneWithoutCallingUnderlyingChecks() {
        assertEquals(CourseRoles.NONE, api.courseRolesOf(null, userId));
        assertEquals(CourseRoles.NONE, api.courseRolesOf(courseId, null));
        verify(api, never()).canManageCourse(any(), any());
        verify(api, never()).isCourseTeamMember(any(), any());
        verify(api, never()).canGrade(any(), any());
    }

    @Test
    void fallbackFailureFromCanManageCoursePropagatesUnchanged() {
        when(api.canManageCourse(courseId, userId))
                .thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "FEATURE_NOT_READY", "Course unavailable"));

        ApiException ex = assertThrows(ApiException.class, () -> api.courseRolesOf(courseId, userId));
        assertEquals("FEATURE_NOT_READY", ex.getCode());
    }
}
