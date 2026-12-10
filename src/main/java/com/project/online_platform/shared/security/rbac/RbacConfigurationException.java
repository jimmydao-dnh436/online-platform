package com.project.online_platform.shared.security.rbac;

import java.util.List;

/**
 * Thrown while the application starts when the {@code roles}, {@code permissions} and {@code role_permissions}
 * tables disagree with the {@link RoleCode} and {@link Permission} enums. The message lists every disagreement so
 * one failed start is enough to fix them all.
 */
public class RbacConfigurationException extends IllegalStateException {

    private final List<String> problems;

    public RbacConfigurationException(List<String> problems) {
        super("The RBAC tables do not match the Java enums: " + String.join("; ", problems));
        this.problems = List.copyOf(problems);
    }

    /** One human-readable line per disagreement. */
    public List<String> problems() {
        return problems;
    }
}
