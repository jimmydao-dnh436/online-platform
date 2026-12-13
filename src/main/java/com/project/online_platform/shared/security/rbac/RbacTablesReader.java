package com.project.online_platform.shared.security.rbac;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;

/** Reads the three RBAC tables with plain SQL (three small SELECTs, run once at startup). */
public class RbacTablesReader {

    private final JdbcTemplate jdbc;

    public RbacTablesReader(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public RbacTables read() {
        Map<String, String> roles = codeToScope("SELECT code, scope FROM roles");
        Map<String, String> permissions = codeToScope("SELECT code, scope FROM permissions");
        List<RbacTables.Grant> grants = jdbc.query(
                "SELECT role_code, permission_code FROM role_permissions",
                (rs, row) -> new RbacTables.Grant(rs.getString("role_code"), rs.getString("permission_code")));
        return new RbacTables(roles, permissions, grants);
    }

    private Map<String, String> codeToScope(String sql) {
        Map<String, String> result = new LinkedHashMap<>();
        jdbc.query(sql, rs -> {
            result.put(rs.getString("code"), rs.getString("scope"));
        });
        return result;
    }
}
