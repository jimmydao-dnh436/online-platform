package com.project.online_platform.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.ConnectionCallback;

import com.project.online_platform.support.PostgresIntegrationTest;
import com.zaxxer.hikari.HikariDataSource;

/**
 * Upgrade path of migration V17 (backfill of {@code courses.hidden_by_admin} from the audit log). A scratch schema of
 * the test database is migrated to version 16, filled with courses and audit entries written the way the application
 * wrote them before V17, migrated to version 17 and compared. A clean install is covered by every other PostgreSQL
 * test, because Flyway runs at context start.
 */
class V17MigrationUpgradePostgresTest extends PostgresIntegrationTest {

    private static final String SCHEMA = "mig_hidden_v17";
    /** Version the optimistic-lock counter is given, so the test can prove the migration does not touch it. */
    private static final long VERSION = 7L;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    @AfterEach
    void dropTheScratchSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    /** A Flyway bound to the scratch schema through its own connections, so the shared pool is not touched. */
    private Flyway flywayUpTo(String target) throws SQLException {
        HikariDataSource pool = dataSource.unwrap(HikariDataSource.class);
        return Flyway.configure()
                .dataSource(pool.getJdbcUrl(), pool.getUsername(), pool.getPassword())
                .schemas(SCHEMA)
                .locations("classpath:db/migration")
                .target(target)
                .load();
    }

    private UUID admin;
    private UUID owner;
    private UUID category;

    private void seedPeopleAndCategory() {
        admin = UUID.randomUUID();
        owner = UUID.randomUUID();
        for (UUID user : new UUID[] { admin, owner }) {
            String token = user.toString().replace("-", "").substring(0, 16);
            jdbc.update("INSERT INTO " + SCHEMA + ".users (id, username, email, display_name, password_hash) "
                    + "VALUES (?, ?, ?, ?, 'x')", user, "u" + token, token + "@example.test", "User " + token);
        }
        category = UUID.randomUUID();
        jdbc.update("INSERT INTO " + SCHEMA + ".categories (id, title, status, slug, created_at, created_by) "
                + "VALUES (?, 'Cat', 'PUBLIC', ?, now(), ?)", category, "cat-" + category, admin);
    }

    /** A course in the given status; the flag starts FALSE, as V9 left it for every pre-existing row. */
    private UUID course(String status, boolean flag) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO " + SCHEMA + ".courses (id, category_id, instructor_id, title, slug, level, status, "
                + "created_at, updated_at, version, hidden_by_admin) VALUES (?, ?, ?, 'Course', ?, 'BEGINNER', ?, "
                + "now(), now(), ?, ?)", id, category, owner, "course-" + id, status, VERSION, flag);
        return id;
    }

    private void audit(String action, UUID target, String targetType, String at) {
        jdbc.update("INSERT INTO " + SCHEMA + ".audit_entries (id, actor_id, action, target_type, target_id, "
                + "occurred_at) VALUES (?, ?, ?, ?, ?, ?::timestamptz)",
                UUID.randomUUID(), admin, action, targetType, target, at);
    }

    private boolean flag(UUID course) {
        return jdbc.queryForObject("SELECT hidden_by_admin FROM " + SCHEMA + ".courses WHERE id = ?",
                Boolean.class, course);
    }

    @Test
    void upgradingFromVersion16FlagsOnlyCoursesStillHiddenByTheirLastAdministratorHide() throws Exception {
        flywayUpTo("16").migrate();
        seedPeopleAndCategory();

        UUID hiddenByAdmin = course("HIDDEN", false);
        audit("COURSE_HIDDEN", hiddenByAdmin, "COURSE", "2026-10-01T10:00:00Z");

        // Hidden by the owner: no audit entry exists, so nothing says an administrator did it.
        UUID hiddenByOwner = course("HIDDEN", false);

        // An administrator hid it, then restored it, then the owner hid it again: the restore came after the hide.
        UUID ownerHidAgain = course("HIDDEN", false);
        audit("COURSE_HIDDEN", ownerHidAgain, "COURSE", "2026-10-01T10:00:00Z");
        audit("COURSE_RESTORED", ownerHidAgain, "COURSE", "2026-10-02T10:00:00Z");

        // Hidden, restored, then hidden by an administrator again: the newest hide has no restore after it.
        UUID hiddenAgainByAdmin = course("HIDDEN", false);
        audit("COURSE_HIDDEN", hiddenAgainByAdmin, "COURSE", "2026-10-01T10:00:00Z");
        audit("COURSE_RESTORED", hiddenAgainByAdmin, "COURSE", "2026-10-02T10:00:00Z");
        audit("COURSE_HIDDEN", hiddenAgainByAdmin, "COURSE", "2026-10-03T10:00:00Z");

        // Restored after the hide, so the course is PUBLISHED again.
        UUID restored = course("PUBLISHED", false);
        audit("COURSE_HIDDEN", restored, "COURSE", "2026-10-01T10:00:00Z");
        audit("COURSE_RESTORED", restored, "COURSE", "2026-10-02T10:00:00Z");

        // A hide entry for a course that is not HIDDEN any more (status changed by other means) is not enough.
        UUID notHiddenNow = course("DRAFT", false);
        audit("COURSE_HIDDEN", notHiddenNow, "COURSE", "2026-10-01T10:00:00Z");

        // Hide and restore recorded at the same instant cannot be ordered, so the course is left unflagged.
        UUID sameInstant = course("HIDDEN", false);
        audit("COURSE_HIDDEN", sameInstant, "COURSE", "2026-10-01T10:00:00Z");
        audit("COURSE_RESTORED", sameInstant, "COURSE", "2026-10-01T10:00:00Z");

        // An entry about another kind of target that happens to carry the course id is not a course hide.
        UUID otherTargetType = course("HIDDEN", false);
        audit("ACCOUNT_LOCKED", otherTargetType, "ACCOUNT", "2026-10-01T10:00:00Z");

        // Already flagged rows stay flagged whatever the audit log says.
        UUID alreadyFlagged = course("HIDDEN", true);

        flywayUpTo("17").migrate();

        assertThat(flag(hiddenByAdmin)).as("hidden by an administrator, never restored").isTrue();
        assertThat(flag(hiddenAgainByAdmin)).as("hide after the last restore").isTrue();
        assertThat(flag(alreadyFlagged)).isTrue();
        assertThat(flag(hiddenByOwner)).as("no audit entry: hidden by the owner").isFalse();
        assertThat(flag(ownerHidAgain)).as("restore after the administrator's hide").isFalse();
        assertThat(flag(restored)).isFalse();
        assertThat(flag(notHiddenNow)).isFalse();
        assertThat(flag(sameInstant)).as("ambiguous order is not flagged").isFalse();
        assertThat(flag(otherTargetType)).isFalse();

        // The optimistic-lock counter and the status are not touched by the backfill.
        assertThat(jdbc.queryForList("SELECT DISTINCT version FROM " + SCHEMA + ".courses", Long.class))
                .containsExactly(VERSION);
        assertThat(jdbc.queryForObject("SELECT status FROM " + SCHEMA + ".courses WHERE id = ?", String.class,
                hiddenByAdmin)).isEqualTo("HIDDEN");

        // Running the same SQL again changes nothing (idempotent).
        assertThat(runBackfillAgain()).as("rows updated by a second run").isZero();
    }

    @Test
    void aCourseHiddenAgainByItsOwnerAfterAnAdministratorHideIsFlaggedByTheBackfill() throws Exception {
        flywayUpTo("16").migrate();
        seedPeopleAndCategory();

        // Known limitation, recorded as the current behaviour: an administrator hid the course, then the owner
        // republished it and hid it again herself. Neither owner action is audited, so the log still says "hidden
        // by an administrator, never restored" and the backfill flags the course. The migration comment explains
        // how to review such courses by hand.
        UUID ownerHidAfterAdminHide = course("HIDDEN", false);
        audit("COURSE_HIDDEN", ownerHidAfterAdminHide, "COURSE", "2026-10-01T10:00:00Z");

        flywayUpTo("17").migrate();

        assertThat(flag(ownerHidAfterAdminHide)).isTrue();
    }

    /** Executes the V17 script a second time inside the scratch schema and returns how many rows it updated. */
    private int runBackfillAgain() throws Exception {
        String sql = new String(new ClassPathResource("db/migration/V17__backfill_hidden_by_admin.sql")
                .getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        return jdbc.execute((ConnectionCallback<Integer>) connection -> {
            try (Statement statement = connection.createStatement()) {
                // The pooled connection is returned to the pool afterwards, so its search_path is restored.
                statement.execute("SET search_path TO " + SCHEMA);
                try {
                    return statement.executeUpdate(sql);
                } finally {
                    statement.execute("RESET search_path");
                }
            }
        });
    }
}
