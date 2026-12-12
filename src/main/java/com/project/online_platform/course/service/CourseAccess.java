package com.project.online_platform.course.service;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.exception.CourseErrors;
import com.project.online_platform.course.repository.CourseRepository;
import com.project.online_platform.course.repository.CourseTeamMemberRepository;
import com.project.online_platform.shared.security.rbac.AccessPolicy;
import com.project.online_platform.shared.security.rbac.CourseRoles;
import com.project.online_platform.shared.security.rbac.Permission;

/**
 * FR-CRS-13: the single place where the Course module decides "may this user do X in this course?".
 * <p>
 * A service names the {@link Permission} it needs (for example {@code COURSE_CONTENT_UPDATE}); it never tests
 * "is the owner". The roles of the user in the course are derived here (creator = COURSE_ADMIN, teaching assistant
 * = INSTRUCTOR) and the {@link AccessPolicy} answers from the {@code role_permissions} table. With the default
 * matrix only COURSE_ADMIN holds the course permissions, so the visible result is unchanged: the owner passes, a
 * teaching assistant or a stranger gets 403.
 */
@Component
public class CourseAccess {

    private final CourseRepository courses;
    private final CourseTeamMemberRepository teamMembers;
    private final AccessPolicy policy;

    public CourseAccess(CourseRepository courses, CourseTeamMemberRepository teamMembers, AccessPolicy policy) {
        this.courses = courses;
        this.teamMembers = teamMembers;
        this.policy = policy;
    }

    /**
     * Loads the course and checks that the user holds {@code permission} in it. Use it for reads.
     *
     * @throws com.project.online_platform.shared.error.ApiException 404 when the course does not exist,
     *                                                                403 when the user lacks the permission
     */
    public Course requirePermission(UUID courseId, UUID userId, Permission permission) {
        Course course = courses.findById(courseId)
                .orElseThrow(() -> CourseErrors.courseNotFound(courseId));
        return requireAllowed(course, userId, permission);
    }

    /**
     * Same check as {@link #requirePermission}, but the row is read with {@code SELECT ... FOR UPDATE}, so the
     * caller holds the course lock until its transaction ends. Use it for every write that must be ordered against
     * other writes of the same course. Lock order across the module: Course, then Section, then Lesson (and
     * Course, then Category).
     * <p>
     * The lock is taken BEFORE the permission is checked, on purpose. Deciding who may act needs the locked row
     * (its owner column) and the same locked transaction must see a consistent course; checking first with a plain
     * read and then locking would need a second query for every write. The price is that a stranger or an
     * assistant holds the row lock for the few milliseconds until the 403 rolls the transaction back; they cannot
     * change anything while holding it.
     */
    public Course requirePermissionForUpdate(UUID courseId, UUID userId, Permission permission) {
        Course course = courses.findByIdForUpdate(courseId)
                .orElseThrow(() -> CourseErrors.courseNotFound(courseId));
        return requireAllowed(course, userId, permission);
    }

    private Course requireAllowed(Course course, UUID userId, Permission permission) {
        if (!policy.allows(rolesOf(course, userId), permission)) {
            throw CourseErrors.forbidden();
        }
        return course;
    }

    /**
     * Same rule as {@code CourseApiAdapter.courseRolesOf}, but the creator is read from the course row that is
     * already loaded (and possibly locked), so the owner case costs no extra query and cannot disagree with the
     * row the caller is about to change.
     */
    private CourseRoles rolesOf(Course course, UUID userId) {
        if (course.getInstructorId().equals(userId)) {
            return CourseRoles.courseAdmin();
        }
        return teamMembers.findByCourseIdAndUserId(course.getId(), userId)
                .map(member -> CourseRoles.instructor(member.isCanGrade()))
                .orElse(CourseRoles.NONE);
    }
}
