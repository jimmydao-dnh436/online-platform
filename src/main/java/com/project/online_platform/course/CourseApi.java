package com.project.online_platform.course;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Public API of the Course module for other modules (CON-10: modules use public interfaces only).
 * <p>
 * The methods below are what the Learning module (UC-LRN-01..06, UC-OFF-06) and the Administration module
 * (UC-ADM-02, UC-ADM-04) need. <b>Implemented by the Course module (Tây, Minh)</b>, e.g.
 * {@code CourseService implements CourseApi}. See docs/api/learning-api.md section 8 and docs/api/admin-api.md section 8.
 */
public interface CourseApi {

    /** Course header; empty when the id does not exist. */
    Optional<CourseRef> findCourse(UUID courseId);

    /** Batch version of {@link #findCourse(UUID)}; unknown ids are absent from the map. */
    Map<UUID, CourseRef> findCourses(Collection<UUID> courseIds);

    /**
     * Lessons of a course in the order the instructor chose (chapter position, then lesson position).
     * Every lesson that a learner can study is returned; this list defines progress (BR-LRN-01).
     */
    List<LessonRef> findOrderedLessons(UUID courseId);

    /** Batch lookup of lessons by id; unknown ids are absent from the map. */
    Map<UUID, LessonRef> findLessons(Collection<UUID> lessonIds);

    /** True when the user is the owner or a teaching assistant of the course (BR-CRS-03). */
    boolean isCourseTeamMember(UUID courseId, UUID userId);

    /**
     * True only for the owner. Announcements, deadlines and discussion moderation use this instead of
     * {@link #isCourseTeamMember} so a teaching assistant does not inherit management powers.
     */
    boolean canManageCourse(UUID courseId, UUID userId);

    /** True for the owner or a teaching assistant whose grading permission is enabled (FR-CRS-14). */
    boolean canGrade(UUID courseId, UUID userId);

    /** FR-ADM-03: every course whatever its visibility; query matches the title; visibility may be null. */
    Page<CourseRef> searchCourses(String query, String visibility, Pageable pageable);

    /**
     * FR-ADM-04: an administrator hides a course (visibility HIDDEN) or restores it (back to PUBLISHED).
     * Must reject other transitions with an exception.
     */
    CourseRef changeVisibilityByAdmin(UUID courseId, String newVisibility);
}
