package com.project.online_platform.shared.security.rbac;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Every role the permission matrix knows. The set must match the {@code roles} table (migration V8) exactly; the
 * application refuses to start otherwise (see {@link RolePermissionRegistry}).
 * <p>
 * There is no table that assigns a role to a user. Each role is derived from data that already exists:
 * <table>
 * <caption>Where each role comes from</caption>
 * <tr><th>Role</th><th>Scope</th><th>Held by</th></tr>
 * <tr><td>ACCOUNT</td><td>PLATFORM</td><td>every authenticated account (implicit)</td></tr>
 * <tr><td>ADMIN</td><td>PLATFORM</td><td>an account whose token {@code roles} claim contains {@code ADMIN}</td></tr>
 * <tr><td>COURSE_ADMIN</td><td>COURSE</td><td>the creator of the course ({@code courses.instructor_id})</td></tr>
 * <tr><td>INSTRUCTOR</td><td>COURSE</td><td>a teaching assistant ({@code course_team_members} row)</td></tr>
 * <tr><td>STUDENT</td><td>COURSE</td><td>an ACTIVE or COMPLETED enrolment</td></tr>
 * </table>
 * COURSE_ADMIN is deliberately not called ADMIN: ADMIN is the platform administrator, COURSE_ADMIN owns one course.
 */
public enum RoleCode {

    ACCOUNT("ACCOUNT", RbacScope.PLATFORM),
    ADMIN("ADMIN", RbacScope.PLATFORM),
    COURSE_ADMIN("COURSE_ADMIN", RbacScope.COURSE),
    INSTRUCTOR("INSTRUCTOR", RbacScope.COURSE),
    STUDENT("STUDENT", RbacScope.COURSE);

    private static final Map<String, RoleCode> BY_CODE = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(RoleCode::code, Function.identity()));

    private final String code;
    private final RbacScope scope;

    RoleCode(String code, RbacScope scope) {
        this.code = code;
        this.scope = scope;
    }

    /** The value stored in {@code roles.code}. */
    public String code() {
        return code;
    }

    public RbacScope scope() {
        return scope;
    }

    /** Looks a role up by its table code; empty when no constant has that code. */
    public static Optional<RoleCode> fromCode(String code) {
        // The immutable map throws on a null key, so a null code is answered here.
        return code == null ? Optional.empty() : Optional.ofNullable(BY_CODE.get(code));
    }
}
