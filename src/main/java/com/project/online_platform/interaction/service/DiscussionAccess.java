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
import com.project.online_platform.shared.security.rbac.AccessPolicy;
import com.project.online_platform.shared.security.rbac.Permission;

/** Checks who may read, write or moderate a lesson discussion (BR-INT-01). */
@Component
public class DiscussionAccess {

    private final CourseApi courseApi;
    private final LearningApi learningApi;
    private final AccessPolicy policy;

    public DiscussionAccess(CourseApi courseApi, LearningApi learningApi, AccessPolicy policy) {
        this.courseApi = courseApi;
        this.learningApi = learningApi;
        this.policy = policy;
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
        if (isHidden(courseId)) {
            throw InteractionErrors.courseHidden();
        }
    }

    /** True when the course is HIDDEN, by its owner or by an administrator. */
    public boolean isHidden(UUID courseId) {
        return courseApi.findCourse(courseId)
                .map(course -> CourseRef.HIDDEN.equals(course.visibility()))
                .orElse(false);
    }

    /**
     * A platform administrator, or a user whose course roles hold {@code discussion:moderate}: the owner
     * (COURSE_ADMIN) and the teaching assistants (INSTRUCTOR). The permission is asked instead of
     * {@code canManageCourse} because that one is owner-only (it is backed by {@code course:update}, which also
     * controls announcements and deadlines), and assistants must remove comments without gaining those powers.
     */
    public boolean isModerator(UUID userId, boolean admin, UUID courseId) {
        return admin || policy.allows(courseApi.courseRolesOf(courseId, userId), Permission.DISCUSSION_MODERATE);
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
