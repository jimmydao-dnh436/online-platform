package com.project.online_platform.interaction.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.shared.error.ApiException;

/** A teaching assistant participates but does not moderate or announce. */
class DiscussionAccessTest {

    private final CourseApi courseApi = mock(CourseApi.class);
    private final LearningApi learningApi = mock(LearningApi.class);
    private final DiscussionAccess access = new DiscussionAccess(courseApi, learningApi);

    private final UUID courseId = UUID.randomUUID();
    private final UUID owner = UUID.randomUUID();
    private final UUID assistant = UUID.randomUUID();

    @Test
    void teachingAssistantMayParticipate() {
        when(courseApi.isCourseTeamMember(courseId, assistant)).thenReturn(true);

        assertDoesNotThrow(() -> access.requireParticipant(assistant, false, courseId));
    }

    @Test
    void teachingAssistantCannotModerate() {
        when(courseApi.canManageCourse(courseId, assistant)).thenReturn(false);

        assertFalse(access.isModerator(assistant, false, courseId));
    }

    @Test
    void teachingAssistantCannotAnnounceOrCreateDeadlines() {
        when(courseApi.findCourse(courseId)).thenReturn(Optional.of(
                new CourseRef(courseId, "Java", "PUBLISHED", owner, "Owner", null)));
        when(courseApi.canManageCourse(courseId, assistant)).thenReturn(false);

        ApiException error = assertThrows(ApiException.class,
                () -> access.requireCourseManager(assistant, courseId));

        assertEquals("NOT_COURSE_TEAM", error.getCode());
    }

    @Test
    void ownerCanManageTheCourse() {
        when(courseApi.findCourse(courseId)).thenReturn(Optional.of(
                new CourseRef(courseId, "Java", "PUBLISHED", owner, "Owner", null)));
        when(courseApi.canManageCourse(courseId, owner)).thenReturn(true);

        assertTrue(access.isModerator(owner, false, courseId));
        assertDoesNotThrow(() -> access.requireCourseManager(owner, courseId));
    }

    @Test
    void writingNeedsParticipationAndAVisibleCourse() {
        UUID learner = UUID.randomUUID();
        when(learningApi.isEnrolled(learner, courseId)).thenReturn(true);
        when(courseApi.findCourse(courseId)).thenReturn(Optional.of(
                new CourseRef(courseId, "Java", "PUBLISHED", owner, "Owner", null)));

        assertDoesNotThrow(() -> access.requireWritableParticipant(learner, false, courseId));
    }

    @Test
    void writingIsRefusedWhenTheCourseIsHidden() {
        UUID learner = UUID.randomUUID();
        when(learningApi.isEnrolled(learner, courseId)).thenReturn(true);
        when(courseApi.findCourse(courseId)).thenReturn(Optional.of(
                new CourseRef(courseId, "Java", CourseRef.HIDDEN, owner, "Owner", null)));

        ApiException error = assertThrows(ApiException.class,
                () -> access.requireWritableParticipant(learner, false, courseId));

        assertEquals("COURSE_HIDDEN", error.getCode());
    }

    @Test
    void writingIsRefusedForSomeoneWhoIsNoLongerEnrolled() {
        UUID former = UUID.randomUUID();
        when(learningApi.isEnrolled(former, courseId)).thenReturn(false);
        when(courseApi.isCourseTeamMember(courseId, former)).thenReturn(false);

        ApiException error = assertThrows(ApiException.class,
                () -> access.requireWritableParticipant(former, false, courseId));

        assertEquals("DISCUSSION_FORBIDDEN", error.getCode());
    }
}
