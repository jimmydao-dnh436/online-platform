package com.project.online_platform.interaction.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * The supported upgrade path of V14: a database that is already at V7 and holds duplicate DEADLINE_REMINDER
 * notifications (written by the old, non-atomic job) must migrate without failing on the new unique index, keeping one
 * copy. A clean install (V1 to latest) is exercised by every PostgreSQL test of the build.
 * <p>
 * It creates and drops a throw-away database next to the test database, so it needs {@code DB_URL} to point at a
 * server where the user may create databases (the project's disposable test PostgreSQL).
 */
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class V14MigrationUpgradeTest {

    @Test
    void duplicateDeadlineNotificationsAreCollapsedWhenUpgradingFromV7() throws Exception {
        String baseUrl = System.getenv("DB_URL");
        String user = System.getenv("DB_USERNAME");
        String password = System.getenv("DB_PASSWORD");
        String scratch = "la_v14_upgrade_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        // jdbc:postgresql://host:port/dbname[?params] -> the same server, another database name.
        int slash = baseUrl.indexOf('/', "jdbc:postgresql://".length());
        String query = baseUrl.contains("?") ? baseUrl.substring(baseUrl.indexOf('?')) : "";
        String scratchUrl = baseUrl.substring(0, slash + 1) + scratch + query;

        try (Connection admin = DriverManager.getConnection(baseUrl, user, password);
                Statement statement = admin.createStatement()) {
            statement.execute("CREATE DATABASE " + scratch);
        }
        try {
            Flyway.configure().dataSource(scratchUrl, user, password).target("7").load().migrate();

            UUID learner = UUID.randomUUID();
            UUID reminder = UUID.randomUUID();
            try (Connection db = DriverManager.getConnection(scratchUrl, user, password);
                    Statement sql = db.createStatement()) {
                sql.execute("INSERT INTO users (id, username, email, display_name, password_hash) VALUES ('" + learner
                        + "', 'upgradeuser', 'upgrade@example.test', 'Upgrade', 'x')");
                // Two copies of the same reminder notification (older one first) and one unrelated row.
                String insert = "INSERT INTO notifications (id, user_id, type, title, reference_id, created_at) VALUES ('%s', '"
                        + learner + "', 'DEADLINE_REMINDER', 't', '" + reminder + "', '%s')";
                sql.execute(insert.formatted(UUID.randomUUID(), "2026-11-01T10:00:00Z"));
                sql.execute(insert.formatted(UUID.randomUUID(), "2026-11-01T11:00:00Z"));
                sql.execute("INSERT INTO notifications (id, user_id, type, title, created_at) VALUES ('"
                        + UUID.randomUUID() + "', '" + learner + "', 'DEADLINE_REMINDER', 'no reference', now()), ('"
                        + UUID.randomUUID() + "', '" + learner + "', 'DEADLINE_REMINDER', 'no reference', now())");
            }

            Flyway.configure().dataSource(scratchUrl, user, password).target("14").load().migrate();

            try (Connection db = DriverManager.getConnection(scratchUrl, user, password);
                    Statement sql = db.createStatement()) {
                var kept = sql.executeQuery("SELECT count(*) FROM notifications WHERE reference_id = '" + reminder + "'");
                kept.next();
                assertThat(kept.getInt(1)).isEqualTo(1);
                // Rows without a reference are not duplicates of each other and stay.
                var unreferenced = sql.executeQuery("SELECT count(*) FROM notifications WHERE reference_id IS NULL");
                unreferenced.next();
                assertThat(unreferenced.getInt(1)).isEqualTo(2);
                var claimed = sql.executeQuery("SELECT count(*) FROM information_schema.columns "
                        + "WHERE table_name = 'deadline_reminders' AND column_name = 'claimed_at'");
                claimed.next();
                assertThat(claimed.getInt(1)).isEqualTo(1);
            }
        } finally {
            try (Connection admin = DriverManager.getConnection(baseUrl, user, password);
                    Statement statement = admin.createStatement()) {
                statement.execute("DROP DATABASE IF EXISTS " + scratch + " WITH (FORCE)");
            } catch (SQLException ignored) {
                // The scratch database is disposable; a failed drop must not hide the test result.
            }
        }
    }
}
