package com.project.online_platform.shared.security.rbac;

/**
 * Where a role or a permission applies.
 * <ul>
 * <li>{@link #PLATFORM}: the whole application. The caller's platform roles come from the access token.</li>
 * <li>{@link #COURSE}: one course at a time. The caller's roles in that course are looked up in the database
 * ({@code CourseApi.courseRolesOf}), so one user can be COURSE_ADMIN in course A and STUDENT in course B.</li>
 * </ul>
 * The values are stored as text in the {@code scope} columns of {@code roles} and {@code permissions}.
 */
public enum RbacScope {
    PLATFORM,
    COURSE
}
