package com.project.online_platform.shared.security.rbac;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * The startup validation: every way the tables can disagree with the enums must make building the registry fail,
 * and the message must name the problem. No database: the tables are plain maps here.
 */
class RolePermissionRegistryTest {

    private final RbacTables seed = RbacTestPolicies.seededTables();

    private RbacConfigurationException failureOf(Map<String, String> roles, Map<String, String> permissions,
            List<RbacTables.Grant> grants) {
        return assertThrows(RbacConfigurationException.class,
                () -> RolePermissionRegistry.fromTables(new RbacTables(roles, permissions, grants)));
    }

    private static <V> Map<String, V> without(Map<String, V> map, String key) {
        Map<String, V> copy = new LinkedHashMap<>(map);
        copy.remove(key);
        return copy;
    }

    private static <V> Map<String, V> with(Map<String, V> map, String key, V value) {
        Map<String, V> copy = new LinkedHashMap<>(map);
        copy.put(key, value);
        return copy;
    }

    @Test
    void theSeededTablesBuildAndMatchTheExpectedMatrix() {
        RolePermissionRegistry registry = RolePermissionRegistry.fromTables(seed);

        for (RoleCode role : RoleCode.values()) {
            assertEquals(RbacTestPolicies.EXPECTED_SEED.get(role), registry.permissionsOf(role), role.code());
        }
    }

    @Test
    void aRoleWithoutAnyGrantStillHasAnEmptySet() {
        // INSTRUCTOR holds one grant since V16, so the grant is removed here to get a role with none.
        List<RbacTables.Grant> withoutInstructor = seed.grants().stream()
                .filter(g -> !g.roleCode().equals("INSTRUCTOR")).toList();
        RolePermissionRegistry registry = RolePermissionRegistry.fromTables(
                new RbacTables(seed.roles(), seed.permissions(), withoutInstructor));

        assertTrue(registry.permissionsOf(RoleCode.INSTRUCTOR).isEmpty());
    }

    @Test
    void theSeededInstructorHoldsTheGrantsOfV16V21AndV25() {
        RolePermissionRegistry registry = RolePermissionRegistry.fromTables(seed);

        assertEquals(java.util.EnumSet.of(Permission.COURSE_CONTENT_READ, Permission.COURSE_LEARNERS_READ,
                Permission.DISCUSSION_MODERATE), registry.permissionsOf(RoleCode.INSTRUCTOR));
    }

    @Test
    void thePermissionSetsCannotBeChangedAfterStartup() {
        RolePermissionRegistry registry = RolePermissionRegistry.fromTables(seed);

        assertThrows(UnsupportedOperationException.class,
                () -> registry.permissionsOf(RoleCode.STUDENT).add(Permission.COURSE_CREATE));
    }

    @Test
    void aPermissionInTheEnumButNotInTheTableFailsTheStart() {
        // The migration forgot a permission that the code uses: callers would be denied (or crash) at runtime.
        List<RbacTables.Grant> grants = seed.grants().stream()
                .filter(g -> !g.permissionCode().equals("assessment:grade")).toList();

        RbacConfigurationException e = failureOf(seed.roles(), without(seed.permissions(), "assessment:grade"), grants);

        assertEquals(1, e.problems().size(), e.getMessage());
        assertTrue(e.problems().get(0).contains("ASSESSMENT_GRADE"), e.getMessage());
    }

    @Test
    void aPermissionInTheTableButNotInTheEnumFailsTheStart() {
        // The migration added a permission no code knows: it could never be checked.
        RbacConfigurationException e = failureOf(seed.roles(), with(seed.permissions(), "report:export", "COURSE"),
                seed.grants());

        assertEquals(1, e.problems().size(), e.getMessage());
        assertTrue(e.problems().get(0).contains("report:export"), e.getMessage());
    }

    @Test
    void aRoleInTheEnumButNotInTheTableFailsTheStart() {
        List<RbacTables.Grant> grants = seed.grants().stream()
                .filter(g -> !g.roleCode().equals("STUDENT")).toList();

        RbacConfigurationException e = failureOf(without(seed.roles(), "STUDENT"), seed.permissions(), grants);

        assertEquals(1, e.problems().size(), e.getMessage());
        assertTrue(e.problems().get(0).contains("RoleCode.STUDENT"), e.getMessage());
    }

    @Test
    void aRoleInTheTableButNotInTheEnumFailsTheStart() {
        RbacConfigurationException e = failureOf(with(seed.roles(), "AUDITOR", "PLATFORM"), seed.permissions(),
                seed.grants());

        assertEquals(1, e.problems().size(), e.getMessage());
        assertTrue(e.problems().get(0).contains("AUDITOR"), e.getMessage());
    }

    @Test
    void aScopeThatDisagreesFailsTheStartForRolesAndPermissions() {
        RbacConfigurationException roleScope = failureOf(with(seed.roles(), "STUDENT", "PLATFORM"),
                seed.permissions(), seed.grants().stream()
                        .filter(g -> !g.roleCode().equals("STUDENT")).toList());
        // Moving STUDENT to PLATFORM also makes its two COURSE grants cross-scope, hence the filtered grants above.
        assertTrue(roleScope.getMessage().contains("role 'STUDENT' has scope PLATFORM"), roleScope.getMessage());

        RbacConfigurationException permissionScope = failureOf(seed.roles(),
                with(seed.permissions(), "assessment:take", "PLATFORM"),
                seed.grants().stream().filter(g -> !g.permissionCode().equals("assessment:take")).toList());
        assertTrue(permissionScope.getMessage().contains("permission 'assessment:take' has scope PLATFORM"),
                permissionScope.getMessage());
    }

    @Test
    void aGrantAcrossScopesFailsTheStart() {
        // A COURSE role holding a PLATFORM permission would never be consulted: reject it instead of ignoring it.
        List<RbacTables.Grant> grants = new ArrayList<>(seed.grants());
        grants.add(new RbacTables.Grant("STUDENT", "category:manage"));

        RbacConfigurationException e = failureOf(seed.roles(), seed.permissions(), grants);

        assertEquals(1, e.problems().size(), e.getMessage());
        assertTrue(e.problems().get(0).contains("grants a PLATFORM permission to a COURSE role"), e.getMessage());
    }

    @Test
    void aGrantNamingAnUnknownCodeFailsTheStart() {
        List<RbacTables.Grant> grants = new ArrayList<>(seed.grants());
        grants.add(new RbacTables.Grant("GHOST", "course:create"));
        grants.add(new RbacTables.Grant("ACCOUNT", "ghost:power"));

        RbacConfigurationException e = failureOf(seed.roles(), seed.permissions(), grants);

        assertEquals(2, e.problems().size(), e.getMessage());
    }

    @Test
    void everyDisagreementIsReportedInOneFailure() {
        RbacConfigurationException e = failureOf(
                with(without(seed.roles(), "INSTRUCTOR"), "AUDITOR", "PLATFORM"),
                with(without(seed.permissions(), "course:create"), "report:export", "COURSE"),
                seed.grants().stream().filter(g -> !g.permissionCode().equals("course:create")).toList());

        // Four independent problems, so one failed start is enough to fix them all.
        assertEquals(4, e.problems().size(), e.getMessage());
    }

    @Test
    void anEmptyDatabaseFailsTheStartWithOneProblemPerEnumConstant() {
        RbacConfigurationException e = failureOf(Map.of(), Map.of(), List.of());

        assertEquals(RoleCode.values().length + Permission.values().length, e.problems().size());
    }

    @Test
    void lookupByCodeIsNullSafe() {
        assertTrue(RoleCode.fromCode(null).isEmpty());
        assertTrue(Permission.fromCode(null).isEmpty());
        assertTrue(Permission.fromCode("nope").isEmpty());
        assertEquals(Permission.COURSE_CREATE, Permission.fromCode("course:create").orElseThrow());
    }

    @Test
    void migrationsV8AndV16OnClasspathMatchTheExpectedMatrixWithoutRequiringADatabase() throws IOException {
        String stripped = readMigration("V8__rbac_roles_permissions.sql").replaceAll("(?m)--.*$", "");
        RbacTables v8 = parseV8Tables(stripped);
        // V16 adds one grant on top of V8 (teaching assistants may read learners), so the expected matrix is both.
        String v16 = readMigration("V16__grant_learners_read_to_instructor.sql").replaceAll("(?m)--.*$", "");
        // V21 adds the discussion:moderate permission and its two grants (COURSE_ADMIN and INSTRUCTOR).
        String v21 = readMigration("V21__notification_preferences.sql").replaceAll("(?m)--.*$", "");
        List<RbacTables.Grant> grants = new ArrayList<>(v8.grants());
        grants.addAll(parseGrants(v16));
        grants.addAll(parseGrants(v21));
        Map<String, String> permissions = new LinkedHashMap<>(v8.permissions());
        permissions.putAll(parseTwoColumnInsert(v21, "permissions"));
        // V25 adds course:content:read and its two grants (COURSE_ADMIN and INSTRUCTOR).
        String v25 = readMigration("V25__lesson_deletion_and_assistant_content_read.sql").replaceAll("(?m)--.*$", "");
        grants.addAll(parseGrants(v25));
        permissions.putAll(parseTwoColumnInsert(v25, "permissions"));
        // V23 removes assessment:grades:publish (publish grades was dropped): the grants first, then the permission.
        String v23 = readMigration("V23__remove_publish_grades.sql").replaceAll("(?m)--.*$", "");
        String removed = "assessment:grades:publish";
        assertTrue(v23.contains("DELETE FROM role_permissions WHERE permission_code = '" + removed + "'"));
        assertTrue(v23.contains("DELETE FROM permissions WHERE code = '" + removed + "'"));
        grants.removeIf(g -> g.permissionCode().equals(removed));
        permissions.remove(removed);
        RbacTables fromSql = new RbacTables(v8.roles(), permissions, grants);

        assertEquals(seed.roles(), fromSql.roles());
        assertEquals(seed.permissions(), fromSql.permissions());
        assertEquals(Set.copyOf(seed.grants()), Set.copyOf(fromSql.grants()));
        assertEquals(seed.grants().size(), fromSql.grants().size());

        // S1 invariant: course:update backs CourseApi.canManageCourse (announcements, deadlines, moderation),
        // so only COURSE_ADMIN may hold it in the default seed.
        RolePermissionRegistry registry = RolePermissionRegistry.fromTables(fromSql);
        for (RoleCode role : RoleCode.values()) {
            assertEquals(role == RoleCode.COURSE_ADMIN,
                    registry.permissionsOf(role).contains(Permission.COURSE_UPDATE),
                    "Unexpected course:update grant on " + role);
        }
    }

    private String readMigration(String fileName) throws IOException {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("db/migration/" + fileName)) {
            if (in == null) {
                throw new IllegalStateException(fileName + " not found on classpath");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static RbacTables parseV8Tables(String sql) {
        Map<String, String> roles = parseTwoColumnInsert(sql, "roles");
        Map<String, String> permissions = parseTwoColumnInsert(sql, "permissions");
        return new RbacTables(roles, permissions, parseGrants(sql));
    }

    /** Every (role, permission) pair of the INSERT INTO role_permissions block; ON CONFLICT clauses are ignored. */
    private static List<RbacTables.Grant> parseGrants(String sql) {
        List<RbacTables.Grant> grants = new ArrayList<>();
        Matcher block = Pattern.compile(
                "INSERT\\s+INTO\\s+role_permissions\\s*\\([^)]*\\)\\s*VALUES\\s*([^;]+);",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(sql);
        if (!block.find()) {
            throw new IllegalStateException("No INSERT INTO role_permissions block found");
        }
        Matcher pair = Pattern.compile("\\(\\s*'([^']+)'\\s*,\\s*'([^']+)'\\s*\\)").matcher(block.group(1));
        while (pair.find()) {
            grants.add(new RbacTables.Grant(pair.group(1), pair.group(2)));
        }
        return grants;
    }

    private static Map<String, String> parseTwoColumnInsert(String sql, String table) {
        Map<String, String> rows = new LinkedHashMap<>();
        Matcher block = Pattern.compile(
                "INSERT\\s+INTO\\s+" + table + "\\s*\\([^)]*\\)\\s*VALUES\\s*([^;]+);",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(sql);
        if (!block.find()) {
            throw new IllegalStateException("No INSERT INTO " + table + " block found in V8");
        }
        Matcher pair = Pattern.compile("\\(\\s*'([^']+)'\\s*,\\s*'([^']+)'\\s*\\)").matcher(block.group(1));
        while (pair.find()) {
            rows.put(pair.group(1), pair.group(2));
        }
        return rows;
    }
}
