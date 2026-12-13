package com.project.online_platform.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import com.project.online_platform.support.PostgresIntegrationTest;
import com.zaxxer.hikari.HikariDataSource;

/**
 * Upgrade path of V19 (audit CHECK constraints widened for category actions): a scratch schema is migrated to 18,
 * filled with entries written by the old code, migrated to 19, and must keep every row while accepting the new values.
 */
class V19MigrationUpgradePostgresTest extends PostgresIntegrationTest {

    private static final String SCHEMA = "mig_audit_v19";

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

    private void audit(UUID actor, String action, String targetType) {
        jdbc.update("INSERT INTO " + SCHEMA + ".audit_entries (id, actor_id, action, target_type, target_id, "
                + "occurred_at) VALUES (?, ?, ?, ?, ?, now())", UUID.randomUUID(), actor, action, targetType,
                UUID.randomUUID());
    }

    @Test
    void upgradingFromVersion18KeepsOldEntriesAndAcceptsTheCategoryActions() throws Exception {
        flywayUpTo("18").migrate();
        UUID actor = UUID.randomUUID();
        jdbc.update("INSERT INTO " + SCHEMA + ".users (id, username, email, display_name, password_hash) "
                + "VALUES (?, 'audit19', 'audit19@example.test', 'Admin', 'x')", actor);
        String[][] old = { { "ACCOUNT_LOCKED", "ACCOUNT" }, { "ACCOUNT_UNLOCKED", "ACCOUNT" },
                { "COURSE_HIDDEN", "COURSE" }, { "COURSE_RESTORED", "COURSE" }, { "REPORT_RESOLVED", "REPORT" },
                { "REPORT_DISMISSED", "REPORT" } };
        for (String[] row : old) {
            audit(actor, row[0], row[1]);
        }
        // Before V19 a category entry is refused by the old CHECK.
        assertThatThrownBy(() -> audit(actor, "CATEGORY_CREATED", "CATEGORY"))
                .isInstanceOf(DataIntegrityViolationException.class);

        flywayUpTo("19").migrate();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM " + SCHEMA + ".audit_entries", Integer.class))
                .isEqualTo(old.length);
        audit(actor, "CATEGORY_CREATED", "CATEGORY");
        audit(actor, "CATEGORY_VISIBILITY_CHANGED", "CATEGORY");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM " + SCHEMA + ".audit_entries", Integer.class))
                .isEqualTo(old.length + 2);

        // The constraints are still real: unknown values and a mismatching spelling are refused.
        assertThatThrownBy(() -> audit(actor, "CATEGORY_DELETED", "CATEGORY"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> audit(actor, "COURSE_HIDDEN", "LESSON"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
