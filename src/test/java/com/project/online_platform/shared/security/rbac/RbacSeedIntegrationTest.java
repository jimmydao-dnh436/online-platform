package com.project.online_platform.shared.security.rbac;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import com.project.online_platform.support.PostgresIntegrationTest;

/**
 * Migrations V8 and V16 on a real PostgreSQL: the seeded tables match the Java enums and the hand-written matrix, the
 * constraints hold, the upgrade from V7 keeps existing data, and a mismatch really stops the application context
 * from starting. Runs only when {@code DB_URL} is set (see {@link PostgresIntegrationTest}).
 */
class RbacSeedIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private RolePermissionRegistry registry;
    @Autowired
    private AccessPolicy policy;
    @Autowired
    private DataSource dataSource;
    @Autowired
    private Environment environment;

    // ---- the seed ----

    @Test
    void theApplicationStartedWithTheMatrixSeededByV8AndV16() {
        for (RoleCode role : RoleCode.values()) {
            assertEquals(RbacTestPolicies.EXPECTED_SEED.get(role), registry.permissionsOf(role), role.code());
        }
        // Spot check through the policy the services really use.
        assertTrue(policy.allows(Set.of(RoleCode.COURSE_ADMIN), Permission.ASSESSMENT_GRADE));
        assertTrue(!policy.allows(Set.of(RoleCode.STUDENT), Permission.ASSESSMENT_GRADE));
    }

    @Test
    void everyEnumConstantHasARowAndEveryRowHasAConstantWithTheSameScope() {
        RbacTables tables = new RbacTablesReader(jdbc).read();

        Map<String, String> expectedRoles = new HashMap<>();
        for (RoleCode role : RoleCode.values()) {
            expectedRoles.put(role.code(), role.scope().name());
        }
        Map<String, String> expectedPermissions = new HashMap<>();
        for (Permission permission : Permission.values()) {
            expectedPermissions.put(permission.code(), permission.scope().name());
        }
        assertEquals(expectedRoles, tables.roles());
        assertEquals(expectedPermissions, tables.permissions());
    }

    @Test
    void theGrantsInTheTableAreExactlyTheExpectedMatrix() {
        RbacTables tables = new RbacTablesReader(jdbc).read();

        Set<RbacTables.Grant> actual = new HashSet<>(tables.grants());
        Set<RbacTables.Grant> expected = new HashSet<>(RbacTestPolicies.seededTables().grants());
        assertEquals(expected, actual);
        // 20 grants in the default matrix: the 16 of V8, INSTRUCTOR > course:learners:read from V16, the two
        // discussion:moderate grants from V21, minus assessment:grades:publish removed by V23, plus the two
        // course:content:read grants from V25 (guards a silent duplicate that a Set would hide).
        assertEquals(20, tables.grants().size());
        assertEquals(5, tables.roles().size());
        assertEquals(17, tables.permissions().size());
        assertFalse(tables.permissions().containsKey("assessment:grades:publish"));
    }

    @Test
    void flywayRecordedV8AndV16AsApplied() {
        for (String version : List.of("8", "16", "21", "23", "25")) {
            Boolean success = jdbc.queryForObject(
                    "SELECT success FROM flyway_schema_history WHERE version = ?", Boolean.class, version);

            assertEquals(Boolean.TRUE, success, "migration V" + version);
        }
    }

    @Test
    void theTeachingAssistantHoldsExactlyTheLearnersReadAndDiscussionModerationPermissions() {
        // The only INSTRUCTOR rows of the database (V16, V21 and V25), so a further grant added by mistake would fail
        // here.
        List<String> grants = jdbc.queryForList(
                "SELECT permission_code FROM role_permissions WHERE role_code = 'INSTRUCTOR' ORDER BY 1", String.class);
        assertEquals(List.of("course:content:read", "course:learners:read", "discussion:moderate"), grants);

        assertEquals(java.util.EnumSet.of(Permission.COURSE_CONTENT_READ, Permission.COURSE_LEARNERS_READ,
                Permission.DISCUSSION_MODERATE), registry.permissionsOf(RoleCode.INSTRUCTOR));
        // The grant must not leak management powers: course:update stays with COURSE_ADMIN alone.
        assertTrue(!policy.allows(Set.of(RoleCode.INSTRUCTOR), Permission.COURSE_UPDATE));
    }

    // ---- constraints ----

    @Test
    void aScopeOutsideTheAllowedValuesIsRejectedByTheDatabase() {
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("INSERT INTO roles (code, scope) VALUES ('X_ROLE', 'GLOBAL')"));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("INSERT INTO permissions (code, scope) VALUES ('x:perm', 'global')"));
    }

    @Test
    void aGrantMustReferenceAnExistingRoleAndPermission() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO role_permissions (role_code, permission_code) VALUES ('NO_SUCH_ROLE', 'course:create')"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO role_permissions (role_code, permission_code) VALUES ('ACCOUNT', 'no:such')"));
    }

    @Test
    void theSamePairCannotBeGrantedTwice() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO role_permissions (role_code, permission_code) VALUES ('ACCOUNT', 'course:create')"));
    }

    @Test
    void aRoleCannotBeDeletedWhileItHoldsGrants() {
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("DELETE FROM roles WHERE code = 'STUDENT'"));
    }

    // ---- a mismatch must stop the start ----

    /**
     * Runs {@code body} on one connection inside a transaction that is always rolled back, so the extra row it
     * inserts is visible to the registry loader but never reaches the shared database.
     */
    private void withUncommittedRows(List<String> statements, Consumer<JdbcTemplate> body)
            throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                // suppressClose = true: the wrapper never closes the connection, the try-with-resources above does,
                // and only after the rollback below.
                JdbcTemplate scoped = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
                statements.forEach(scoped::update);
                body.accept(scoped);
            } finally {
                connection.rollback();
            }
        }
    }

    @Test
    void aPermissionRowWithoutAnEnumConstantMakesTheLoaderFail() throws SQLException {
        withUncommittedRows(List.of("INSERT INTO permissions (code, scope) VALUES ('report:export', 'COURSE')"),
                scoped -> {
                    RbacConfigurationException e = assertThrows(RbacConfigurationException.class,
                            () -> RolePermissionRegistry.fromTables(new RbacTablesReader(scoped).read()));
                    assertTrue(e.getMessage().contains("report:export"), e.getMessage());
                });
    }

    @Test
    void aMissingPermissionRowMakesTheApplicationContextFailToStart() throws SQLException {
        // Delete one permission together with its grants, as a bad migration would.
        withUncommittedRows(List.of(
                "DELETE FROM role_permissions WHERE permission_code = 'assessment:take'",
                "DELETE FROM permissions WHERE code = 'assessment:take'"), scoped -> {
                    new ApplicationContextRunner()
                            .withBean(JdbcTemplate.class, () -> scoped)
                            .withUserConfiguration(RbacConfiguration.class)
                            .run(context -> {
                                assertThat(context).hasFailed();
                                assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(RbacConfigurationException.class);
                                assertThat(context.getStartupFailure()).hasStackTraceContaining("ASSESSMENT_TAKE");
                            });
                });
    }

    @Test
    void theUnchangedTablesStartTheRbacBeansAndTheConverterUsesThePolicy() throws SQLException {
        withUncommittedRows(List.of(), scoped -> new ApplicationContextRunner()
                .withBean(JdbcTemplate.class, () -> scoped)
                .withUserConfiguration(RbacConfiguration.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(AccessPolicy.class);
                    assertThat(context).hasSingleBean(JwtPermissionAuthoritiesConverter.class);
                }));
    }

    @Test
    void theRolledBackRowsNeverReachedTheDatabase() {
        // The tests above insert and delete inside rolled-back transactions; nothing may have leaked.
        assertEquals(17, jdbc.queryForObject("SELECT count(*) FROM permissions", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM permissions WHERE code = 'report:export'", Integer.class));
    }

    // ---- upgrade from V7 ----

    @Test
    void upgradingADatabaseAtV7KeepsItsRowsAndAddsTheSeededMatrix() {
        String schema = "rbac_upgrade_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        try {
            Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema)
                    .target("7").load().migrate();

            // A user that exists before RBAC is introduced.
            jdbc.update("INSERT INTO " + schema + ".users (id, username, email, display_name, password_hash)"
                    + " VALUES (?, 'old_user', 'old@example.test', 'Old User', 'x')", UUID.randomUUID());
            Integer tablesBefore = jdbc.queryForObject("SELECT count(*) FROM information_schema.tables"
                    + " WHERE table_schema = ? AND table_name IN ('roles','permissions','role_permissions')",
                    Integer.class, schema);
            assertEquals(0, tablesBefore);

            Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).load().migrate();

            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM " + schema + ".users", Integer.class));
            Set<String> grants = jdbc.queryForList(
                    "SELECT role_code || '>' || permission_code FROM " + schema + ".role_permissions", String.class)
                    .stream().collect(Collectors.toSet());
            Set<String> expected = RbacTestPolicies.seededTables().grants().stream()
                    .map(g -> g.roleCode() + ">" + g.permissionCode()).collect(Collectors.toSet());
            assertEquals(expected, grants);
        } finally {
            jdbc.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }

    @Test
    void upgradingADatabaseAtV14AddsOnlyTheInstructorGrantAndTheV16SqlIsIdempotent() throws Exception {
        String schema = "rbac_v16_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        try {
            // A database as released before this change: V8 seeded the matrix, V16 is not there yet.
            Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema)
                    .target("14").load().migrate();
            assertEquals(16, jdbc.queryForObject("SELECT count(*) FROM " + schema + ".role_permissions", Integer.class));
            assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM " + schema
                    + ".role_permissions WHERE role_code = 'INSTRUCTOR'", Integer.class));

            // Stop at V16 on purpose: later migrations add their own grants (V21: discussion:moderate).
            Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).target("16").load().migrate();

            assertEquals(17, jdbc.queryForObject("SELECT count(*) FROM " + schema + ".role_permissions", Integer.class));
            assertEquals(List.of("course:learners:read"), jdbc.queryForList("SELECT permission_code FROM " + schema
                    + ".role_permissions WHERE role_code = 'INSTRUCTOR'", String.class));

            // Running the statement of V16 again (for example after a manual insert) must neither fail nor duplicate.
            String v16;
            try (var in = getClass().getClassLoader()
                    .getResourceAsStream("db/migration/V16__grant_learners_read_to_instructor.sql")) {
                v16 = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            }
            // The table name is qualified instead of changing search_path, which would leak into the pooled connection.
            assertTrue(v16.contains("INSERT INTO role_permissions"), "V16 must insert into role_permissions");
            jdbc.execute(v16.replace("INSERT INTO role_permissions", "INSERT INTO " + schema + ".role_permissions"));
            assertEquals(17, jdbc.queryForObject("SELECT count(*) FROM " + schema + ".role_permissions", Integer.class));

            // V21 on top of that database adds the permission and exactly its two grants, and keeps every older row.
            Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).target("21").load().migrate();
            assertEquals(List.of("COURSE_ADMIN", "INSTRUCTOR"), jdbc.queryForList("SELECT role_code FROM " + schema
                    + ".role_permissions WHERE permission_code = 'discussion:moderate' ORDER BY 1", String.class));
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM " + schema
                    + ".permissions WHERE code = 'discussion:moderate' AND scope = 'COURSE'", Integer.class));

            // V23 on top of that database removes assessment:grades:publish (its grant first, then the permission),
            // keeps every other row and leaves the deprecated grades_published column in place.
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM " + schema
                    + ".role_permissions WHERE permission_code = 'assessment:grades:publish'", Integer.class));
            Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).target("23").load().migrate();
            assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM " + schema
                    + ".role_permissions WHERE permission_code = 'assessment:grades:publish'", Integer.class));
            assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM " + schema
                    + ".permissions WHERE code = 'assessment:grades:publish'", Integer.class));
            assertEquals(18, jdbc.queryForObject("SELECT count(*) FROM " + schema + ".role_permissions", Integer.class));
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM information_schema.columns WHERE table_schema = ? "
                    + "AND table_name = 'assessments' AND column_name = 'grades_published'", Integer.class, schema));
        } finally {
            jdbc.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }

    @Test
    void springBootRunsFlywayBeforeRbacConfigurationReadsTablesOnAnEmptySchema() {
        String schema = "rbac_boot_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        jdbc.execute("CREATE SCHEMA " + schema);
        try {
            new ApplicationContextRunner()
                    .withConfiguration(AutoConfigurations.of(
                            DataSourceAutoConfiguration.class,
                            JdbcTemplateAutoConfiguration.class,
                            FlywayAutoConfiguration.class))
                    .withUserConfiguration(RbacConfiguration.class)
                    .withPropertyValues(
                            "spring.datasource.url=" + environment.getRequiredProperty("spring.datasource.url"),
                            "spring.datasource.username=" + environment.getRequiredProperty("spring.datasource.username"),
                            "spring.datasource.password=" + environment.getRequiredProperty("spring.datasource.password"),
                            "spring.datasource.hikari.schema=" + schema,
                            "spring.flyway.schemas=" + schema,
                            "spring.flyway.default-schema=" + schema)
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        RolePermissionRegistry booted = context.getBean(RolePermissionRegistry.class);
                        assertEquals(RbacTestPolicies.EXPECTED_SEED.get(RoleCode.COURSE_ADMIN),
                                booted.permissionsOf(RoleCode.COURSE_ADMIN));
                    });
        } finally {
            jdbc.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }
}
