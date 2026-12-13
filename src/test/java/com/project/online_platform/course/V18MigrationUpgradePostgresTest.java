package com.project.online_platform.course;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.ConnectionCallback;

import com.project.online_platform.shared.web.HttpUrls;
import com.project.online_platform.support.PostgresIntegrationTest;
import com.zaxxer.hikari.HikariDataSource;

/**
 * Upgrade path of V18 (clean-up of {@code courses.thumbnail_url}): a scratch schema is migrated to 17, filled with
 * clean and dirty URLs, migrated to 18 and compared. The expectation for every row is also checked against
 * {@link HttpUrls}, so the SQL and the Java rule cannot drift apart unnoticed.
 */
class V18MigrationUpgradePostgresTest extends PostgresIntegrationTest {

    private static final String SCHEMA = "mig_thumb_v18";

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    @AfterEach
    void dropTheScratchSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    private Flyway flywayUpTo(String target) throws SQLException {
        HikariDataSource pool = dataSource.unwrap(HikariDataSource.class);
        return Flyway.configure()
                .dataSource(pool.getJdbcUrl(), pool.getUsername(), pool.getPassword())
                .schemas(SCHEMA).locations("classpath:db/migration").target(target).load();
    }

    private UUID owner;
    private UUID category;

    private UUID course(String thumbnail) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO " + SCHEMA + ".courses (id, category_id, instructor_id, title, slug, level, status, "
                + "created_at, updated_at, version, thumbnail_url) VALUES (?, ?, ?, 'C', ?, 'BEGINNER', 'PUBLISHED', "
                + "now(), now(), 4, ?)", id, category, owner, "c-" + id, thumbnail);
        return id;
    }

    private String thumbnail(UUID course) {
        return jdbc.queryForObject("SELECT thumbnail_url FROM " + SCHEMA + ".courses WHERE id = ?", String.class,
                course);
    }

    @Test
    void upgradingFromVersion17ClearsOnlyThumbnailsTheApplicationWouldRefuse() throws Exception {
        flywayUpTo("17").migrate();
        owner = UUID.randomUUID();
        category = UUID.randomUUID();
        jdbc.update("INSERT INTO " + SCHEMA + ".users (id, username, email, display_name, password_hash) "
                + "VALUES (?, 'owner18', 'owner18@example.test', 'Owner', 'x')", owner);
        jdbc.update("INSERT INTO " + SCHEMA + ".categories (id, title, status, slug, created_at, created_by) "
                + "VALUES (?, 'Cat', 'PUBLIC', 'cat-18', now(), ?)", category, owner);

        Map<String, Boolean> keep = new LinkedHashMap<>();
        keep.put("https://cdn.example.com/a.png", true);
        keep.put("HTTP://Example.com:8080/x?y=1#z", true);
        keep.put("http://localhost", true);
        keep.put("https://cdn.example.com/" + "a".repeat(470), true);
        keep.put("javascript:alert(1)", false);
        keep.put("data:image/png;base64,AAAA", false);
        keep.put("file:///etc/passwd", false);
        keep.put("ftp://example.com/a.png", false);
        keep.put("/relative/a.png", false);
        keep.put("http:///nohost", false);
        keep.put("https://trusted.example.com@evil.example/a.png", false);
        keep.put("https://example.com:70000/a.png", false);
        keep.put("https://example.com/has space.png", false);
        // A value over 500 characters cannot exist: the column is VARCHAR(500). The length test in the SQL is a guard only.

        Map<String, UUID> rows = new LinkedHashMap<>();
        keep.keySet().forEach(url -> rows.put(url, course(url)));
        UUID withoutThumbnail = course(null);
        // Documents that the expectations above are the application's own rule, not a second opinion.
        keep.forEach((url, valid) -> assertThat(HttpUrls.isHttpUrl(url)).as(url).isEqualTo(valid));

        flywayUpTo("18").migrate();

        keep.forEach((url, valid) -> assertThat(thumbnail(rows.get(url)))
                .as(url).isEqualTo(valid ? url : null));
        assertThat(thumbnail(withoutThumbnail)).isNull();
        // The clean-up leaves the optimistic-lock counter alone.
        assertThat(jdbc.queryForList("SELECT DISTINCT version FROM " + SCHEMA + ".courses", Long.class))
                .containsExactly(4L);
        assertThat(runCleanupAgain()).as("rows updated by a second run").isZero();
    }

    private int runCleanupAgain() throws Exception {
        String sql = new String(new ClassPathResource("db/migration/V18__sanitize_course_thumbnail_urls.sql")
                .getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        return jdbc.execute((ConnectionCallback<Integer>) connection -> {
            try (Statement statement = connection.createStatement()) {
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
