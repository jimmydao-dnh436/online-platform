package com.project.online_platform.shared.security.rbac;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Every permission an endpoint or a service can ask for. A caller names the permission it needs and never a role;
 * which role holds which permission is decided only by the {@code role_permissions} table (migration V8), read by
 * {@link RolePermissionRegistry}. Changing who may call what is therefore a new migration, not an endpoint change.
 * <p>
 * The constants must match the {@code permissions} table exactly (same codes, same scopes); the application
 * refuses to start otherwise. {@link #code()} is also the authority name given to Spring Security for PLATFORM
 * permissions, so {@code @PreAuthorize("hasAuthority('category:manage')")} works.
 * <p>
 * Ownership of a record ("this attempt belongs to this user") is not a permission: it stays a separate rule in
 * the service that owns the record.
 */
public enum Permission {

    // PLATFORM scope: not tied to one course.
    COURSE_CREATE("course:create", RbacScope.PLATFORM),
    ENROLMENT_SELF("enrolment:self", RbacScope.PLATFORM),
    CATEGORY_MANAGE("category:manage", RbacScope.PLATFORM),
    COURSE_MODERATE("course:moderate", RbacScope.PLATFORM),

    // COURSE scope: asked per course, against the roles the caller holds in that course.
    /**
     * Edit course metadata; also backs {@code CourseApi.canManageCourse} (used by Interaction for announcements,
     * deadline reminders and discussion moderation), so granting it to another role grants those powers as well.
     */
    COURSE_UPDATE("course:update", RbacScope.COURSE),
    COURSE_CONTENT_UPDATE("course:content:update", RbacScope.COURSE),
    /**
     * Read the chapters, lessons and lesson material of a course through the instructor area, without an enrolment and
     * without progress. Held by COURSE_ADMIN and INSTRUCTOR (V25); it grants no write.
     */
    COURSE_CONTENT_READ("course:content:read", RbacScope.COURSE),
    COURSE_VISIBILITY("course:visibility", RbacScope.COURSE),
    COURSE_TEAM_MANAGE("course:team:manage", RbacScope.COURSE),
    COURSE_LEARNERS_READ("course:learners:read", RbacScope.COURSE),
    LEARNING_STUDY("learning:study", RbacScope.COURSE),
    ASSESSMENT_CREATE("assessment:create", RbacScope.COURSE),
    ASSESSMENT_UPDATE("assessment:update", RbacScope.COURSE),
    ASSESSMENT_PUBLISH("assessment:publish", RbacScope.COURSE),
    /**
     * Grade submissions. In addition to roles holding this permission in {@code role_permissions},
     * {@link AccessPolicy} grants it per assistant when {@link CourseRoles#canGrade()} is {@code true}.
     */
    ASSESSMENT_GRADE("assessment:grade", RbacScope.COURSE),
    ASSESSMENT_TAKE("assessment:take", RbacScope.COURSE),
    /**
     * Remove other users' comments in a lesson discussion of the course. Held by COURSE_ADMIN and INSTRUCTOR (V21), so a
     * teaching assistant moderates without inheriting {@link #COURSE_UPDATE}. Removing one's own comment needs no permission.
     */
    DISCUSSION_MODERATE("discussion:moderate", RbacScope.COURSE);

    private static final Map<String, Permission> BY_CODE = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(Permission::code, Function.identity()));

    private final String code;
    private final RbacScope scope;

    Permission(String code, RbacScope scope) {
        this.code = code;
        this.scope = scope;
    }

    /** The value stored in {@code permissions.code}, for example {@code course:content:update}. */
    public String code() {
        return code;
    }

    public RbacScope scope() {
        return scope;
    }

    /** Looks a permission up by its table code; empty when no constant has that code. */
    public static Optional<Permission> fromCode(String code) {
        // The immutable map throws on a null key, so a null code is answered here.
        return code == null ? Optional.empty() : Optional.ofNullable(BY_CODE.get(code));
    }
}
