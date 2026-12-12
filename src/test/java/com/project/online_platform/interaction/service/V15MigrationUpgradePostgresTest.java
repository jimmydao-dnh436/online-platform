package com.project.online_platform.interaction.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.exception.FlywayValidateException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;

import com.project.online_platform.support.PostgresIntegrationTest;
import com.zaxxer.hikari.HikariDataSource;

/**
 * Upgrade path of migration V15 on a database that already holds content reports. A scratch schema of the test
 * database is migrated to version 14, filled with SQL written for the schema as it was then (no {@code version}
 * column, no uniqueness rule, so duplicate OPEN reports exist), migrated to version 15 and compared. A clean install
 * (V1 to latest) is exercised by every other PostgreSQL test, because Flyway runs at context start.
 */
class V15MigrationUpgradePostgresTest extends PostgresIntegrationTest {

    private static final String SCHEMA = "mig_reports_v15";
    private static final String OUT_OF_ORDER_SCHEMA = "mig_reports_v15_ooo";
    private static final String CLOSED_NOTE = "Duplicate open report closed by migration V15";

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    @AfterEach
    void dropTheScratchSchemas() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
        jdbc.execute("DROP SCHEMA IF EXISTS " + OUT_OF_ORDER_SCHEMA + " CASCADE");
    }

    /** A Flyway bound to a scratch schema through its own connections, so the shared pool is not touched. */
    private Flyway flyway(String schema, String location, String target, boolean outOfOrder) throws SQLException {
        HikariDataSource pool = dataSource.unwrap(HikariDataSource.class);
        return Flyway.configure()
                .dataSource(pool.getJdbcUrl(), pool.getUsername(), pool.getPassword())
                .schemas(schema)
                .locations(location)
                .target(target)
                .outOfOrder(outOfOrder)
                .load();
    }

    private UUID user(String prefix) {
        UUID id = UUID.randomUUID();
        String token = id.toString().replace("-", "").substring(0, 12);
        jdbc.update("INSERT INTO " + SCHEMA + ".users (id, username, email, display_name, password_hash) "
                + "VALUES (?, ?, ?, ?, 'x')", id, prefix + token, prefix + token + "@example.test", prefix + token);
        return id;
    }

    private UUID comment(UUID lesson, UUID course, UUID author) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO " + SCHEMA + ".comments (id, lesson_id, course_id, author_id, content, status, "
                + "created_at, updated_at) VALUES (?, ?, ?, ?, 'text', 'VISIBLE', now(), now())",
                id, lesson, course, author);
        return id;
    }

    private void report(UUID id, UUID comment, UUID reporter, String status, String createdAt) {
        jdbc.update("INSERT INTO " + SCHEMA + ".content_reports (id, comment_id, reporter_id, reason, status, "
                + "created_at) VALUES (?, ?, ?, 'abuse', ?, ?::timestamptz)", id, comment, reporter, status, createdAt);
    }

    private Map<String, Object> row(UUID id) {
        return jdbc.queryForMap("SELECT status, resolved_at IS NOT NULL AS has_resolved_at, resolved_by, "
                + "resolution_note, version FROM " + SCHEMA + ".content_reports WHERE id = ?", id);
    }

    @Test
    void upgradingFromVersion14ClosesDuplicateOpenReportsAndCreatesTheUniqueIndex() throws Exception {
        flyway(SCHEMA, "classpath:db/migration", "14", false).migrate();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM information_schema.columns WHERE table_schema = ? "
                + "AND table_name = 'content_reports' AND column_name = 'version'", Integer.class, SCHEMA))
                .as("no version column before V15").isZero();

        // Data as the application wrote it before V15.
        UUID owner = user("owner");
        UUID author = user("author");
        UUID reporterA = user("repa");
        UUID reporterB = user("repb");
        OffsetDateTime now = OffsetDateTime.now();
        UUID category = UUID.randomUUID();
        UUID course = UUID.randomUUID();
        UUID section = UUID.randomUUID();
        UUID lesson = UUID.randomUUID();
        jdbc.update("INSERT INTO " + SCHEMA + ".categories (id, title, status, slug, created_at, created_by) "
                + "VALUES (?, 'Cat', 'PUBLIC', ?, ?, ?)", category, "cat-" + category, now, owner);
        jdbc.update("INSERT INTO " + SCHEMA + ".courses (id, category_id, instructor_id, title, slug, level, status, "
                + "created_at, updated_at) VALUES (?, ?, ?, 'Course', ?, 'BEGINNER', 'PUBLISHED', ?, ?)",
                course, category, owner, "course-" + course, now, now);
        jdbc.update("INSERT INTO " + SCHEMA + ".sections (id, course_id, title, position) VALUES (?, ?, 'Chapter', 1)",
                section, course);
        jdbc.update("INSERT INTO " + SCHEMA + ".lessons (id, id_section, title, content_type, content_url, position) "
                + "VALUES (?, ?, 'Lesson', 'VIDEO', 'https://example.test/v.mp4', 1)", lesson, section);
        UUID commentOne = comment(lesson, course, author);
        UUID commentTwo = comment(lesson, course, author);

        // Three OPEN reports of the same pair (oldest, middle, newest), a RESOLVED one of the same pair, one OPEN of
        // another reporter, one OPEN of another comment, and two OPEN reports with the very same timestamp.
        UUID oldest = UUID.randomUUID();
        UUID middle = UUID.randomUUID();
        UUID newest = UUID.randomUUID();
        UUID decidedEarlier = UUID.randomUUID();
        UUID otherReporter = UUID.randomUUID();
        UUID otherComment = UUID.randomUUID();
        UUID tieLow = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID tieHigh = UUID.fromString("00000000-0000-0000-0000-000000000002");
        report(oldest, commentOne, reporterA, "OPEN", "2026-11-01T10:00:00Z");
        report(middle, commentOne, reporterA, "OPEN", "2026-11-01T11:00:00Z");
        report(newest, commentOne, reporterA, "OPEN", "2026-11-01T12:00:00Z");
        report(decidedEarlier, commentOne, reporterA, "RESOLVED", "2026-10-01T10:00:00Z");
        report(otherReporter, commentOne, reporterB, "OPEN", "2026-11-01T11:00:00Z");
        report(otherComment, commentTwo, reporterA, "OPEN", "2026-11-01T10:00:00Z");
        report(tieHigh, commentTwo, reporterB, "OPEN", "2026-11-02T10:00:00Z");
        report(tieLow, commentTwo, reporterB, "OPEN", "2026-11-02T10:00:00Z");

        flyway(SCHEMA, "classpath:db/migration", "15", false).migrate();

        // Exactly the oldest OPEN report of each pair survives; the later ones are dismissed with a note.
        assertThat(row(oldest)).containsEntry("status", "OPEN").containsEntry("resolution_note", null);
        for (UUID duplicate : List.of(middle, newest, tieHigh)) {
            assertThat(row(duplicate)).containsEntry("status", "DISMISSED")
                    .containsEntry("resolution_note", CLOSED_NOTE)
                    // Closed by the migration, not by an administrator: the time is recorded, the actor is not.
                    .containsEntry("has_resolved_at", true).containsEntry("resolved_by", null);
        }
        assertThat(row(tieLow)).as("same timestamp: the smaller id is the older one").containsEntry("status", "OPEN");
        // Different reporter, different comment and an already decided report are not duplicates.
        assertThat(row(otherReporter)).containsEntry("status", "OPEN");
        assertThat(row(otherComment)).containsEntry("status", "OPEN");
        assertThat(row(decidedEarlier)).containsEntry("status", "RESOLVED").containsEntry("resolution_note", null)
                .containsEntry("has_resolved_at", false);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM " + SCHEMA + ".content_reports WHERE status = 'OPEN'",
                Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM " + SCHEMA + ".content_reports WHERE status = 'DISMISSED'",
                Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM " + SCHEMA + ".content_reports", Integer.class))
                .as("no report was deleted").isEqualTo(8);

        // The new column: NOT NULL, starts at zero for every existing row.
        assertThat(jdbc.queryForMap("SELECT data_type, is_nullable FROM information_schema.columns WHERE "
                + "table_schema = ? AND table_name = 'content_reports' AND column_name = 'version'", SCHEMA))
                .containsEntry("data_type", "bigint").containsEntry("is_nullable", "NO");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM " + SCHEMA + ".content_reports WHERE version <> 0",
                Integer.class)).isZero();

        // The index exists, is partial, and now refuses a second OPEN report of the same pair.
        assertThat(jdbc.queryForObject("SELECT indexdef FROM pg_indexes WHERE schemaname = ? AND indexname = ?",
                String.class, SCHEMA, "uq_content_reports_open")).contains("UNIQUE").contains("OPEN");
        assertThatThrownBy(() -> report(UUID.randomUUID(), commentOne, reporterA, "OPEN", "2026-11-03T10:00:00Z"))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uq_content_reports_open");
        // ... but a decided report of the same pair does not block a new OPEN one, nor a second decided one.
        report(UUID.randomUUID(), commentOne, reporterB, "DISMISSED", "2026-11-03T10:00:00Z");
        report(UUID.randomUUID(), commentOne, reporterB, "DISMISSED", "2026-11-03T11:00:00Z");

        // V16 (already in the repository) still applies on top of the upgraded schema.
        flyway(SCHEMA, "classpath:db/migration", "latest", false).migrate();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM " + SCHEMA + ".flyway_schema_history WHERE success "
                + "AND version = '16'", Integer.class)).isEqualTo(1);
    }

    /**
     * Evidence for a deployment risk, not a feature: V15 was written after V16 was committed. A database that
     * already applied V16 sees V15 as an older, unapplied migration, which Flyway refuses by default. Such a
     * database needs {@code spring.flyway.out-of-order=true} for one start (or a clean rebuild).
     */
    @Test
    void aDatabaseThatAlreadyAppliedV16IsRefusedV15UnlessOutOfOrderIsEnabled() throws Exception {
        Path withoutV15 = Files.createTempDirectory("migrations_without_v15");
        try {
            Path source = Path.of(getClass().getResource("/db/migration").toURI());
            try (Stream<Path> files = Files.list(source)) {
                for (Path file : files.filter(f -> !f.getFileName().toString().startsWith("V15__")).toList()) {
                    Files.copy(file, withoutV15.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
                }
            }
            // The state of a database that ran the code before V15 existed: V1..V14 and V16.
            flyway(OUT_OF_ORDER_SCHEMA, "filesystem:" + withoutV15.toAbsolutePath(), "latest", false).migrate();

            assertThatThrownBy(() -> flyway(OUT_OF_ORDER_SCHEMA, "classpath:db/migration", "latest", false).migrate())
                    .isInstanceOf(FlywayValidateException.class)
                    .hasMessageContaining("15");

            flyway(OUT_OF_ORDER_SCHEMA, "classpath:db/migration", "latest", true).migrate();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM information_schema.columns WHERE table_schema = ? "
                    + "AND table_name = 'content_reports' AND column_name = 'version'", Integer.class,
                    OUT_OF_ORDER_SCHEMA)).isEqualTo(1);
        } finally {
            deleteQuietly(withoutV15);
        }
    }

    private static void deleteQuietly(Path directory) {
        try (Stream<Path> files = Files.list(directory)) {
            for (Path file : files.toList()) {
                Files.deleteIfExists(file);
            }
            Files.deleteIfExists(directory);
        } catch (IOException ignored) {
            // A temp directory left behind is harmless and must not hide the test result.
        }
    }
}
