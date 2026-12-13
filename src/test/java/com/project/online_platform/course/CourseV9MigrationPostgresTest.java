package com.project.online_platform.course;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.project.online_platform.support.PostgresIntegrationTest;
import com.zaxxer.hikari.HikariDataSource;

/**
 * Upgrade path of migration V9 on a database that already holds course data. A separate schema
 * ({@code mig_course_v9}) of the test database is migrated to version 8, filled with SQL written for the schema as
 * it was at that version, migrated to version 9, and compared. Building an empty database through V1..V9 is already
 * done by every other PostgreSQL test (Flyway runs at context start).
 */
class CourseV9MigrationPostgresTest extends PostgresIntegrationTest {

    private static final String SCHEMA = "mig_course_v9";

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

    @Test
    void upgradingFromVersion8KeepsCoursesAndTheirLinksAndStartsEveryCourseAtVersionZero() throws Exception {
        flywayUpTo("8").migrate();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM information_schema.columns WHERE table_schema = ? "
                + "AND table_name = 'courses' AND column_name IN ('version', 'hidden_by_admin')",
                Integer.class, SCHEMA)).as("columns do not exist before V9").isZero();

        // Data as the application wrote it before V9: two categories, a published and a draft course, content, a team.
        UUID admin = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        UUID assistant = UUID.randomUUID();
        for (UUID user : List.of(admin, owner, assistant)) {
            String token = user.toString().replace("-", "").substring(0, 16);
            jdbc.update("INSERT INTO " + SCHEMA + ".users (id, username, email, display_name, password_hash) "
                    + "VALUES (?, ?, ?, ?, 'x')", user, "u" + token, token + "@example.test", "User " + token);
        }
        OffsetDateTime now = OffsetDateTime.now();
        UUID publicCategory = UUID.randomUUID();
        UUID privateCategory = UUID.randomUUID();
        jdbc.update("INSERT INTO " + SCHEMA + ".categories (id, title, status, slug, created_at, created_by) "
                + "VALUES (?, 'Public', 'PUBLIC', 'public-cat', ?, ?), (?, 'Private', 'PRIVATE', 'private-cat', ?, ?)",
                publicCategory, now, admin, privateCategory, now, admin);
        UUID published = UUID.randomUUID();
        UUID draft = UUID.randomUUID();
        jdbc.update("INSERT INTO " + SCHEMA + ".courses (id, category_id, instructor_id, title, slug, level, status, "
                + "created_at, updated_at, published_at) VALUES (?, ?, ?, 'Published', 'published', 'BEGINNER', "
                + "'PUBLISHED', ?, ?, ?)", published, publicCategory, owner, now, now, now);
        jdbc.update("INSERT INTO " + SCHEMA + ".courses (id, category_id, instructor_id, title, slug, level, status, "
                + "created_at, updated_at) VALUES (?, ?, ?, 'Draft', 'draft', 'ADVANCED', 'DRAFT', ?, ?)",
                draft, privateCategory, owner, now, now);
        UUID section = UUID.randomUUID();
        UUID lesson = UUID.randomUUID();
        jdbc.update("INSERT INTO " + SCHEMA + ".sections (id, course_id, title, position) VALUES (?, ?, 'Chapter', 1)",
                section, published);
        jdbc.update("INSERT INTO " + SCHEMA + ".lessons (id, id_section, title, content_type, content_url, position) "
                + "VALUES (?, ?, 'Lesson', 'VIDEO', 'https://example.test/v.mp4', 1)", lesson, section);
        jdbc.update("INSERT INTO " + SCHEMA + ".course_team_members (id, course_id, user_id, can_grade, added_by, "
                + "added_at, updated_at) VALUES (?, ?, ?, TRUE, ?, ?, ?)",
                UUID.randomUUID(), published, assistant, owner, now, now);
        jdbc.update("INSERT INTO " + SCHEMA + ".course_announcements (id, course_id, author_id, title, content, "
                + "created_at) VALUES (?, ?, ?, 'News', 'Body', ?)", UUID.randomUUID(), published, owner, now);

        flywayUpTo("9").migrate();

        // New columns: right type, NOT NULL, and the documented starting values for the existing rows.
        List<Map<String, Object>> columns = jdbc.queryForList("SELECT column_name, data_type, is_nullable "
                + "FROM information_schema.columns WHERE table_schema = ? AND table_name = 'courses' "
                + "AND column_name IN ('version', 'hidden_by_admin') ORDER BY column_name", SCHEMA);
        assertThat(columns).extracting(c -> c.get("column_name") + ":" + c.get("data_type") + ":" + c.get("is_nullable"))
                .containsExactly("hidden_by_admin:boolean:NO", "version:bigint:NO");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM " + SCHEMA + ".courses WHERE version = 0 "
                + "AND hidden_by_admin = FALSE", Integer.class)).isEqualTo(2);

        // Data and links are unchanged.
        Map<String, Object> publishedRow = jdbc.queryForMap("SELECT category_id, instructor_id, title, slug, status, "
                + "published_at IS NOT NULL AS has_published_at FROM " + SCHEMA + ".courses WHERE id = ?", published);
        assertThat(publishedRow).containsEntry("category_id", publicCategory).containsEntry("instructor_id", owner)
                .containsEntry("title", "Published").containsEntry("slug", "published")
                .containsEntry("status", "PUBLISHED").containsEntry("has_published_at", true);
        assertThat(jdbc.queryForObject("SELECT category_id FROM " + SCHEMA + ".courses WHERE id = ?", UUID.class, draft))
                .as("a course keeps its PRIVATE category").isEqualTo(privateCategory);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM " + SCHEMA + ".categories", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT course_id FROM " + SCHEMA + ".sections WHERE id = ?", UUID.class, section))
                .isEqualTo(published);
        assertThat(jdbc.queryForObject("SELECT id_section FROM " + SCHEMA + ".lessons WHERE id = ?", UUID.class, lesson))
                .isEqualTo(section);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM " + SCHEMA + ".course_team_members WHERE course_id = ? "
                + "AND user_id = ? AND can_grade", Integer.class, published, assistant)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM " + SCHEMA + ".course_announcements WHERE course_id = ?",
                Integer.class, published)).isEqualTo(1);

        // Constraints from earlier versions still hold on the upgraded table.
        assertThat(jdbc.queryForObject("SELECT count(*) FROM information_schema.table_constraints WHERE "
                + "table_schema = ? AND table_name = 'courses' AND constraint_name = 'uk_courses_slug'",
                Integer.class, SCHEMA)).isEqualTo(1);
    }
}
