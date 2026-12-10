package com.project.online_platform.interaction.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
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

    //* Lấy LessonRef từ Module COURSE */
    public LessonRef requireLesson(UUID lessonId) {
        return Optional.ofNullable(courseApi.findLessons(List.of(lessonId)).get(lessonId))
                .orElseThrow(() -> InteractionErrors.lessonNotFound(lessonId));
    }

    /** Các học viên đã tham gia khóa học, hoặc course-team member (gồm giảng viên và các trợ giảng)
     * và admin có quyền xem và tham gia vào discussion (comment) */
    public void requireParticipant(UUID userId, boolean admin, UUID courseId) {
        if (admin || learningApi.isEnrolled(userId, courseId) || courseApi.isCourseTeamMember(courseId, userId)) {
            return;
        }
        throw InteractionErrors.discussionForbidden();
    }

    /**
     * Writing (editing a comment) needs more than reading: the user must still be a participant, and the course
     * must not be hidden. Someone who was un-enrolled, or whose course an administrator hid, keeps no write access
     * to what they posted earlier.
     */
    public void requireWritableParticipant(UUID userId, boolean admin, UUID courseId) {
        requireParticipant(userId, admin, courseId);
        boolean hidden = courseApi.findCourse(courseId)
                .map(course -> CourseRef.HIDDEN.equals(course.visibility()))
                .orElse(false);
        if (hidden) {
            throw InteractionErrors.courseHidden();
        }
    }

    /** Kiểm tra người dùng là admin hoặc chủ của khóa học (instructor)
     * mới có quyền moderate
     */
    public boolean isModerator(UUID userId, boolean admin, UUID courseId) {
        return admin || courseApi.canManageCourse(courseId, userId);
    }

    /** Kiểm tra người dùng có phải là chủ khóa học */
    public void requireCourseManager(UUID userId, UUID courseId) {
        if (courseApi.findCourse(courseId).isEmpty()) {
            throw InteractionErrors.courseNotFound(courseId);
        }
        if (!courseApi.canManageCourse(courseId, userId)) {
            throw InteractionErrors.notCourseManager();
        }
    }
}
