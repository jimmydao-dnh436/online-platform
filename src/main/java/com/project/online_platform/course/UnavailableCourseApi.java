package com.project.online_platform.course;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.annotation.Fallback;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.project.online_platform.shared.error.ApiException;

/**
 * Stand-in for the Course module while no module provides a real {@link CourseApi}.
 * <p>
 * {@code @Fallback}: Spring uses this bean only when there is no other {@code CourseApi} bean, so the
 * application starts even before the Course module is merged. Once the Course module registers its own
 * implementation, Spring uses that one and ignores this class; nothing else has to change.
 * <p>
 * Every method answers 503 FEATURE_NOT_READY, the rule used when the module that owns the data is not
 * available (docs/api/admin-api.md).
 */
@Component
@Fallback
class UnavailableCourseApi implements CourseApi {

    private static ApiException notReady() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "FEATURE_NOT_READY",
                "This function needs the Course module, which is not available yet");
    }

    @Override
    public Optional<CourseRef> findCourse(UUID courseId) {
        throw notReady();
    }

    @Override
    public Map<UUID, CourseRef> findCourses(Collection<UUID> courseIds) {
        throw notReady();
    }

    @Override
    public boolean isInPrivateCategory(UUID courseId) {
        throw notReady();
    }

    @Override
    public void lockForEnrolment(UUID courseId) {
        throw notReady();
    }

    @Override
    public List<LessonRef> findOrderedLessons(UUID courseId) {
        throw notReady();
    }

    @Override
    public Map<UUID, LessonRef> findLessons(Collection<UUID> lessonIds) {
        throw notReady();
    }

    @Override
    public Optional<LessonMaterial> findLessonMaterial(UUID courseId, UUID lessonId) {
        throw notReady();
    }

    @Override
    public boolean isCourseTeamMember(UUID courseId, UUID userId) {
        throw notReady();
    }

    @Override
    public Page<CourseRef> searchCourses(String query, String visibility, Pageable pageable) {
        throw notReady();
    }

    @Override
    public VisibilityChange changeVisibilityByAdmin(UUID courseId, String newVisibility) {
        throw notReady();
    }

    // TODO(after merge): add @Override to the next two methods. The Course module adds them to CourseApi;
    // they are declared here already so that this class still compiles once that module is merged.

    public boolean canManageCourse(UUID courseId, UUID userId) {
        throw notReady();
    }

    public boolean canGrade(UUID courseId, UUID userId) {
        throw notReady();
    }
}
