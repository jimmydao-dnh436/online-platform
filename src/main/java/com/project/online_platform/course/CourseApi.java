package com.project.online_platform.course;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.project.online_platform.shared.security.rbac.CourseRoles;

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
     * True when learners may use the course now: it is PUBLISHED. A HIDDEN course (by its owner or an administrator)
     * and a DRAFT send no reminder and must refuse to start an assessment or to hand out an offline practice package.
     * The category does not matter here: learners already enrolled in a course of a PRIVATE category keep access.
     */
    default boolean isAvailableToLearners(UUID courseId) {
        return findCourse(courseId).map(CourseRef::isPublished).orElse(false);
    }

    /** True when the course belongs to a PRIVATE category, so it takes no new enrolment. */
    boolean isInPrivateCategory(UUID courseId);

    /**
     * Holds a shared lock on the course until the caller's transaction ends. Call it before deciding an enrolment, so
     * the decision is ordered against a team change or a visibility change of the same course, which lock the row for
     * writing. Enrolments do not block each other. It does nothing for an unknown course.
     */
    void lockForEnrolment(UUID courseId);

    /**
     * Lessons of a course in the order the instructor chose (chapter position, then lesson position).
     * Every lesson that a learner can study is returned; this list defines progress (BR-LRN-01).
     */
    List<LessonRef> findOrderedLessons(UUID courseId);

    /** Batch lookup of lessons by id; unknown ids are absent from the map. */
    Map<UUID, LessonRef> findLessons(Collection<UUID> lessonIds);

    /**
     * The material (URL and inline text) of one lesson; empty when the lesson does not exist or does not belong to
     * {@code courseId}, so a caller cannot read a lesson of another course by pairing it with its own course id.
     * <p>
     * This method does not check who is asking. The caller (Learning) must have decided that the user may study the
     * course before it exposes the result.
     */
    Optional<LessonMaterial> findLessonMaterial(UUID courseId, UUID lessonId);

    /** True when the user is the owner or a teaching assistant of the course (BR-CRS-03). */
    boolean isCourseTeamMember(UUID courseId, UUID userId);

    /**
     * True only for the owner. Announcements, deadlines and discussion moderation use this instead of
     * {@link #isCourseTeamMember} so a teaching assistant does not inherit management powers.
     * <p>
     * Backed by {@code Permission.COURSE_UPDATE}: granting {@code course:update} to another course role in
     * {@code role_permissions} also grants those management powers unless dedicated interaction permissions are split out.
     */
    boolean canManageCourse(UUID courseId, UUID userId);

    /** True for the owner or a teaching assistant whose grading permission is enabled (FR-CRS-14). */
    boolean canGrade(UUID courseId, UUID userId);

    /**
     * The course roles the user holds in the course: COURSE_ADMIN for the creator, INSTRUCTOR for a teaching
     * assistant (with the per-assistant {@code can_grade} flag), {@link CourseRoles#NONE} for anybody else. It is
     * the input of {@code AccessPolicy}: callers ask the policy for a {@code Permission} instead of testing a role.
     * STUDENT is not returned here; it comes from the Learning module (enrolment).
     * <p>
     * The default derives the answer from the three methods above so implementations that only define those booleans
     * (such as test stubs) compile without changes, while {@code UnavailableCourseApi}
     * continues to propagate {@code 503 FEATURE_NOT_READY} through {@link #canManageCourse}; the real adapter overrides
     * it with a direct lookup.
     */
    default CourseRoles courseRolesOf(UUID courseId, UUID userId) {
        if (courseId == null || userId == null) {
            return CourseRoles.NONE;
        }
        if (canManageCourse(courseId, userId)) {
            return CourseRoles.courseAdmin();
        }
        if (isCourseTeamMember(courseId, userId)) {
            return CourseRoles.instructor(canGrade(courseId, userId));
        }
        return CourseRoles.NONE;
    }

    /** FR-ADM-03: every course whatever its visibility; query matches the title; visibility may be null. */
    Page<CourseRef> searchCourses(String query, String visibility, Pageable pageable);

    /**
     * FR-ADM-04: an administrator hides a course (visibility HIDDEN) or restores it (back to PUBLISHED).
     * <ul>
     *   <li>Hide: only a PUBLISHED course. The course is marked as hidden by an administrator, so its owner cannot
     *       undo it.</li>
     *   <li>Restore: only a HIDDEN course that an administrator hid, and only when it still has publishable
     *       content (the same rule as the owner's publish).</li>
     *   <li>Asking for the visibility the course already has is not an error: the result has
     *       {@link VisibilityChange#changed()} {@code false}, so the caller records no audit entry and publishes no
     *       event for a change that did not happen. One exception: hiding a course that its owner hid marks it as
     *       hidden by an administrator, which is a change.</li>
     * </ul>
     * Any other transition is rejected with an exception. The course row is locked for the duration of the call, so
     * two administrators acting at once are applied one after the other and exactly one of them sees
     * {@code changed == true}.
     */
    VisibilityChange changeVisibilityByAdmin(UUID courseId, String newVisibility);
}
