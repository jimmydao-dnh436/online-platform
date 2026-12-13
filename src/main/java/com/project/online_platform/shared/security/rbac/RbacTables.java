package com.project.online_platform.shared.security.rbac;

import java.util.List;
import java.util.Map;

/**
 * A plain snapshot of the three RBAC tables. Keeping it separate from JDBC lets the startup validation in
 * {@link RolePermissionRegistry} be tested without a database.
 *
 * @param roles       {@code roles.code -> roles.scope}
 * @param permissions {@code permissions.code -> permissions.scope}
 * @param grants      every {@code role_permissions} row
 */
public record RbacTables(Map<String, String> roles, Map<String, String> permissions, List<Grant> grants) {

    public RbacTables {
        roles = Map.copyOf(roles);
        permissions = Map.copyOf(permissions);
        grants = List.copyOf(grants);
    }

    /** One {@code role_permissions} row. */
    public record Grant(String roleCode, String permissionCode) {
    }
}
