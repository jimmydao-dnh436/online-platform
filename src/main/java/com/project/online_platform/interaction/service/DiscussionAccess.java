package com.project.online_platform.interaction.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.LessonRef;
import com.project.online_platform.interaction.exception.InteractionErrors;
import com.project.online_platform.learning.LearningApi;

/** Checks who may read, write or moderate a lesson discussion (BR-INT-01). */
@Component
public class DiscussionAccess {

    private final CourseApi courseApi;
    private final LearningApi learningApi;

    public DiscussionAccess(CourseApi courseApi, LearningApi learningApi) {
        this.courseApi = courseApi;
        this.learningApi = learningApi;
    }

    public LessonRef requireLesson(UUID lessonId) {
        return Optional.ofNullable(courseApi.findLessons(List.of(lessonId)).get(lessonId))
                .orElseThrow(() -> InteractionErrors.lessonNotFound(lessonId));
    }

    /** Enrolled learners and the course team take part; an administrator may inspect any discussion. */
    public void requireParticipant(UUID userId, boolean admin, UUID courseId) {
        if (admin || learningApi.isEnrolled(userId, courseId) || courseApi.isCourseTeamMember(courseId, userId)) {
            return;
        }
        throw InteractionErrors.discussionForbidden();
    }

    public boolean isModerator(UUID userId, boolean admin, UUID courseId) {
        return admin || courseApi.isCourseTeamMember(courseId, userId);
    }

    public void requireCourseTeam(UUID userId, UUID courseId) {
        if (courseApi.findCourse(courseId).isEmpty()) {
            throw InteractionErrors.courseNotFound(courseId);
        }
        if (!courseApi.isCourseTeamMember(courseId, userId)) {
            throw InteractionErrors.notCourseTeam();
        }
    }
}
