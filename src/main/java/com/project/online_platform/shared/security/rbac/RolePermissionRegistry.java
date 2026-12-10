package com.project.online_platform.shared.security.rbac;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * The permissions each role holds, loaded once at startup from the {@code role_permissions} table and never
 * changed afterwards. It is the single place that answers "which role may do what"; callers only name the
 * {@link Permission} they need.
 * <p>
 * Building it validates the tables against the enums, in both directions:
 * <ul>
 * <li>every {@link RoleCode} and {@link Permission} has a row, and every row has a constant (same code);</li>
 * <li>the scope (PLATFORM or COURSE) agrees between the row and the constant;</li>
 * <li>a role is granted only permissions of its own scope: a COURSE role is asked about one course and a PLATFORM
 * role about the whole platform, so a grant across scopes could never take effect and is a mistake.</li>
 * </ul>
 * Any disagreement throws {@link RbacConfigurationException}, so a bad migration or a forgotten enum constant stops
 * the application at startup instead of silently allowing or denying access. Go equivalent: a {@code main} that
 * panics on an invalid config before it calls {@code ListenAndServe}. Which role holds which permission is data,
 * so those rows are never compared with a fixed list here.
 */
public final class RolePermissionRegistry {

    private final Map<RoleCode, Set<Permission>> permissionsByRole;

    private RolePermissionRegistry(Map<RoleCode, Set<Permission>> permissionsByRole) {
        this.permissionsByRole = permissionsByRole;
    }

    /**
     * Validates a snapshot of the tables against the enums and builds the registry.
     *
     * @throws RbacConfigurationException listing every disagreement found
     */
    public static RolePermissionRegistry fromTables(RbacTables tables) {
        List<String> problems = new ArrayList<>();
        checkRoles(tables, problems);
        checkPermissions(tables, problems);
        checkGrants(tables, problems);
        if (!problems.isEmpty()) {
            throw new RbacConfigurationException(problems);
        }

        // Every role gets an entry, also one without any grant (INSTRUCTOR), so a lookup never returns null.
        Map<RoleCode, Set<Permission>> byRole = new EnumMap<>(RoleCode.class);
        for (RoleCode role : RoleCode.values()) {
            byRole.put(role, EnumSet.noneOf(Permission.class));
        }
        for (RbacTables.Grant grant : tables.grants()) {
            // Both codes were validated above, so these lookups cannot fail.
            RoleCode role = RoleCode.fromCode(grant.roleCode()).orElseThrow();
            Permission permission = Permission.fromCode(grant.permissionCode()).orElseThrow();
            byRole.get(role).add(permission);
        }
        byRole.replaceAll((role, permissions) -> Collections.unmodifiableSet(permissions));
        return new RolePermissionRegistry(Collections.unmodifiableMap(byRole));
    }

    /** The permissions the table grants to a role; empty (never null) when it has none. */
    public Set<Permission> permissionsOf(RoleCode role) {
        return permissionsByRole.get(Objects.requireNonNull(role, "role"));
    }

    private static void checkRoles(RbacTables tables, List<String> problems) {
        for (String code : new TreeSet<>(tables.roles().keySet())) {
            if (RoleCode.fromCode(code).isEmpty()) {
                problems.add("table roles has '" + code + "' but enum RoleCode has no such constant");
            }
        }
        for (RoleCode role : RoleCode.values()) {
            String scope = tables.roles().get(role.code());
            if (scope == null) {
                problems.add("enum RoleCode." + role + " has no row in table roles");
            } else if (!scope.equals(role.scope().name())) {
                problems.add("role '" + role.code() + "' has scope " + scope + " in table roles but "
                        + role.scope() + " in enum RoleCode");
            }
        }
    }

    private static void checkPermissions(RbacTables tables, List<String> problems) {
        for (String code : new TreeSet<>(tables.permissions().keySet())) {
            if (Permission.fromCode(code).isEmpty()) {
                problems.add("table permissions has '" + code + "' but enum Permission has no such constant");
            }
        }
        for (Permission permission : Permission.values()) {
            String scope = tables.permissions().get(permission.code());
            if (scope == null) {
                problems.add("enum Permission." + permission + " ('" + permission.code()
                        + "') has no row in table permissions");
            } else if (!scope.equals(permission.scope().name())) {
                problems.add("permission '" + permission.code() + "' has scope " + scope
                        + " in table permissions but " + permission.scope() + " in enum Permission");
            }
        }
    }

    private static void checkGrants(RbacTables tables, List<String> problems) {
        for (RbacTables.Grant grant : tables.grants()) {
            RoleCode role = RoleCode.fromCode(grant.roleCode()).orElse(null);
            Permission permission = Permission.fromCode(grant.permissionCode()).orElse(null);
            // Foreign keys already prevent unknown codes in PostgreSQL; the check keeps the registry safe for any
            // other source of tables.
            if (role == null) {
                problems.add("role_permissions row (" + grant.roleCode() + ", " + grant.permissionCode()
                        + ") names a role unknown to enum RoleCode");
            }
            if (permission == null) {
                problems.add("role_permissions row (" + grant.roleCode() + ", " + grant.permissionCode()
                        + ") names a permission unknown to enum Permission");
            }
            if (role != null && permission != null && role.scope() != permission.scope()) {
                problems.add("role_permissions row (" + grant.roleCode() + ", " + grant.permissionCode()
                        + ") grants a " + permission.scope() + " permission to a " + role.scope() + " role");
            }
        }
    }
}
