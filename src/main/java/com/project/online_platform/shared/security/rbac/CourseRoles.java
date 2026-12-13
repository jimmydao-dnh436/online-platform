package com.project.online_platform.shared.security.rbac;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * The roles one user holds in one course, as answered by {@code CourseApi.courseRolesOf(courseId, userId)}.
 * <p>
 * Only the roles that come from the course module are here: COURSE_ADMIN (the creator) and INSTRUCTOR (a teaching
 * assistant). STUDENT comes from the Learning module (enrolment) and is added by the caller that needs it.
 *
 * @param roles    COURSE-scope roles held in the course; empty for a user with no role there
 * @param canGrade the per-assistant grading flag ({@code course_team_members.can_grade}). It is an extra grant
 *                 on top of the role: the INSTRUCTOR role has no grading permission of its own, so
 *                 {@link AccessPolicy} adds {@link Permission#ASSESSMENT_GRADE} when the flag is on. The flag is
 *                 dropped (false) when the user is not an INSTRUCTOR, because it only exists on that row.
 */
public record CourseRoles(Set<RoleCode> roles, boolean canGrade) {

    /** A user with no role in the course. */
    public static final CourseRoles NONE = new CourseRoles(Set.of(), false);

    public CourseRoles {
        for (RoleCode role : roles) {
            if (role.scope() != RbacScope.COURSE) {
                throw new IllegalArgumentException("Not a course role: " + role);
            }
        }
        EnumSet<RoleCode> copy = roles.isEmpty() ? EnumSet.noneOf(RoleCode.class) : EnumSet.copyOf(roles);
        canGrade = canGrade && copy.contains(RoleCode.INSTRUCTOR);
        roles = Collections.unmodifiableSet(copy);
    }

    /** The course creator. */
    public static CourseRoles courseAdmin() {
        return new CourseRoles(Set.of(RoleCode.COURSE_ADMIN), false);
    }

    /** A teaching assistant, with or without the grading flag. */
    public static CourseRoles instructor(boolean canGrade) {
        return new CourseRoles(Set.of(RoleCode.INSTRUCTOR), canGrade);
    }

    /** True when the user is the creator or a teaching assistant of the course. */
    public boolean isTeamMember() {
        return roles.contains(RoleCode.COURSE_ADMIN) || roles.contains(RoleCode.INSTRUCTOR);
    }

    /** These roles plus one more, keeping the grading flag; used to add STUDENT from an enrolment. */
    public CourseRoles with(RoleCode extra) {
        EnumSet<RoleCode> merged = roles.isEmpty() ? EnumSet.noneOf(RoleCode.class) : EnumSet.copyOf(roles);
        merged.add(extra);
        return new CourseRoles(merged, canGrade);
    }
}
