package com.project.online_platform.shared.security.rbac;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Answers "may these roles use this permission?" from the {@link RolePermissionRegistry}. It holds no state and
 * does no I/O: finding out which roles a user has (token claims, course ownership, enrolment) is the caller's job,
 * so the same rule is used by controllers, services and background jobs.
 * <p>
 * Callers never test a role name; they ask {@code allows(roles, Permission.X)}. That is what keeps an endpoint
 * unchanged when the matrix changes.
 */
public class AccessPolicy {

    private final RolePermissionRegistry registry;

    public AccessPolicy(RolePermissionRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    /** True when at least one of the roles holds the permission. */
    public boolean allows(Collection<RoleCode> roles, Permission permission) {
        Objects.requireNonNull(roles, "roles");
        Objects.requireNonNull(permission, "permission");
        for (RoleCode role : roles) {
            Objects.requireNonNull(role, "role");
            if (registry.permissionsOf(role).contains(permission)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Course-scope check. Same as {@link #allows(Collection, Permission)} on the user's course roles, plus one
     * extra grant: an INSTRUCTOR whose {@code can_grade} flag is on may {@link Permission#ASSESSMENT_GRADE},
     * because the flag is a per-assistant grant on top of the role (the role itself holds no grading permission).
     *
     * @param extraRoles COURSE-scope roles from other modules that apply in this course, for example STUDENT;
     *                   may be empty, must not contain PLATFORM roles
     */
    public boolean allows(CourseRoles courseRoles, Collection<RoleCode> extraRoles, Permission permission) {
        Objects.requireNonNull(courseRoles, "courseRoles");
        Objects.requireNonNull(extraRoles, "extraRoles");
        Objects.requireNonNull(permission, "permission");
        for (RoleCode extra : extraRoles) {
            Objects.requireNonNull(extra, "extraRole");
            if (extra.scope() != RbacScope.COURSE) {
                throw new IllegalArgumentException("Not a course role: " + extra);
            }
        }
        if (allows(courseRoles.roles(), permission) || allows(extraRoles, permission)) {
            return true;
        }
        return permission == Permission.ASSESSMENT_GRADE && courseRoles.canGrade();
    }

    /** {@link #allows(CourseRoles, Collection, Permission)} for a user with no roles from other modules. */
    public boolean allows(CourseRoles courseRoles, Permission permission) {
        return allows(courseRoles, Set.of(), permission);
    }

    /** Every permission the roles hold together. */
    public Set<Permission> permissionsOf(Collection<RoleCode> roles) {
        Objects.requireNonNull(roles, "roles");
        EnumSet<Permission> result = EnumSet.noneOf(Permission.class);
        for (RoleCode role : roles) {
            Objects.requireNonNull(role, "role");
            result.addAll(registry.permissionsOf(role));
        }
        return result;
    }
}
