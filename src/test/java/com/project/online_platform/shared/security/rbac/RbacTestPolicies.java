package com.project.online_platform.shared.security.rbac;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Test fixtures for the RBAC core, usable by the tests of every module.
 * <p>
 * {@link #EXPECTED_SEED} is the permission matrix written out by hand, independently of migrations V8 and V16. Tests
 * compare the real database to it ({@code RbacSeedIntegrationTest}) and compare the policy built from it to the same
 * table, so a change to the seed has to be made here as well, on purpose, and shows up in review.
 */
public final class RbacTestPolicies {

    /**
     * Role to permissions, exactly as seeded by V8 plus the grants added by V16, V21 and V25. INSTRUCTOR holds
     * course:content:read (V25, read-only), course:learners:read (V16, so teaching assistants keep UC-LRN-06 "course team" access) and discussion:moderate
     * (V21, so they remove comments like the owner); grading still comes from can_grade, and INSTRUCTOR has no
     * course:update, so CourseApi.canManageCourse stays owner-only.
     */
    public static final Map<RoleCode, Set<Permission>> EXPECTED_SEED = expectedSeed();

    private RbacTestPolicies() {
    }

    /** A policy over the default matrix, without a database. */
    public static AccessPolicy seededPolicy() {
        return new AccessPolicy(RolePermissionRegistry.fromTables(seededTables()));
    }

    /** The default matrix as a table snapshot (every role, every permission, every grant of the seed). */
    public static RbacTables seededTables() {
        Map<String, String> roles = new LinkedHashMap<>();
        for (RoleCode role : RoleCode.values()) {
            roles.put(role.code(), role.scope().name());
        }
        Map<String, String> permissions = new LinkedHashMap<>();
        for (Permission permission : Permission.values()) {
            permissions.put(permission.code(), permission.scope().name());
        }
        List<RbacTables.Grant> grants = new ArrayList<>();
        EXPECTED_SEED.forEach((role, held) -> held.forEach(
                permission -> grants.add(new RbacTables.Grant(role.code(), permission.code()))));
        return new RbacTables(roles, permissions, grants);
    }

    private static Map<RoleCode, Set<Permission>> expectedSeed() {
        Map<RoleCode, Set<Permission>> seed = new EnumMap<>(RoleCode.class);
        seed.put(RoleCode.ACCOUNT, EnumSet.of(Permission.COURSE_CREATE, Permission.ENROLMENT_SELF));
        seed.put(RoleCode.ADMIN, EnumSet.of(Permission.CATEGORY_MANAGE, Permission.COURSE_MODERATE));
        seed.put(RoleCode.COURSE_ADMIN, EnumSet.of(
                Permission.COURSE_UPDATE, Permission.COURSE_CONTENT_UPDATE, Permission.COURSE_VISIBILITY,
                Permission.COURSE_TEAM_MANAGE, Permission.COURSE_LEARNERS_READ,
                Permission.ASSESSMENT_CREATE, Permission.ASSESSMENT_UPDATE, Permission.ASSESSMENT_PUBLISH,
                Permission.ASSESSMENT_GRADE, Permission.DISCUSSION_MODERATE, Permission.COURSE_CONTENT_READ));
        seed.put(RoleCode.INSTRUCTOR, EnumSet.of(Permission.COURSE_LEARNERS_READ, Permission.DISCUSSION_MODERATE,
                Permission.COURSE_CONTENT_READ));
        seed.put(RoleCode.STUDENT, EnumSet.of(Permission.LEARNING_STUDY, Permission.ASSESSMENT_TAKE));
        return seed;
    }
}
