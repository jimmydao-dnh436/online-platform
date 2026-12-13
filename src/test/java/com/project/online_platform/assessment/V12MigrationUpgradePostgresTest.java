package com.project.online_platform.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;

import com.project.online_platform.support.PostgresIntegrationTest;
import com.zaxxer.hikari.HikariDataSource;

/**
 * Upgrade path of migration V12 on a database that already holds assessments. A scratch schema of the test database
 * is migrated to version 11, filled with data as the application wrote it then, and migrated to version 12.
 * <p>
 * What the tests record about V12 as it is written today:
 * <ul>
 *   <li>on clean data it adds the version columns, turns the earned points of essays of SUBMITTED attempts into
 *       NULL ("not graded yet") and creates the unique index on (assessment, question order);</li>
 *   <li>on data that already has two questions with the same order in one assessment it does NOT clean up: the
 *       unique index cannot be built, so the whole migration fails. Flyway runs it in one PostgreSQL transaction, so
 *       nothing of V12 is left behind and the database stays at version 11. The duplicates have to be removed by
 *       hand before the application is started again.</li>
 * </ul>
 * V12 is not edited here (it may already be applied elsewhere); the clean-up used by the last test is the manual
 * SQL an operator would run.
 */
class V12MigrationUpgradePostgresTest extends PostgresIntegrationTest {

    private static final String SCHEMA = "mig_assessment_v12";
    /** Id of the unanswered question that claims an order already used; it sorts after every other question. */
    private static final UUID DUPLICATE_ID = UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");

    /** Lists every (assessment, order) held by more than one question: run it before upgrading from V11. */
    private static final String FIND_DUPLICATE_ORDERS = "SELECT assessment_id, question_order, count(*) AS questions "
            + "FROM " + SCHEMA + ".assessment_questions GROUP BY assessment_id, question_order HAVING count(*) > 1";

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
                .schemas(SCHEMA)
                .locations("classpath:db/migration")
                .target(target)
                .load();
    }

    private UUID teacher;
    private UUID student;
    private UUID assessment;
    private UUID choice;
    private UUID essay;
    private UUID submittedAttempt;
    private UUID gradedAttempt;

    /** Data as it exists at V11: one quiz with a choice and an essay question, one SUBMITTED and one GRADED attempt. */
    private void seedVersion11Data() {
        teacher = UUID.randomUUID();
        student = UUID.randomUUID();
        for (UUID user : List.of(teacher, student)) {
            String token = user.toString().replace("-", "").substring(0, 16);
            jdbc.update("INSERT INTO " + SCHEMA + ".users (id, username, email, display_name, password_hash) "
                    + "VALUES (?, ?, ?, ?, 'x')", user, "u" + token, token + "@example.test", "User " + token);
        }
        assessment = UUID.randomUUID();
        jdbc.update("INSERT INTO " + SCHEMA + ".assessments (id, course_id, title, mode, status, total_points, "
                + "created_by) VALUES (?, ?, 'Quiz', 'GRADED', 'PUBLISHED', 11, ?)",
                assessment, UUID.randomUUID(), teacher);
        // Fixed ids that sort below DUPLICATE_ID: the clean-up below keeps the lowest id of a group, so the questions
        // that already have answers must be the ones kept, whatever random ids the other rows get.
        choice = question(UUID.fromString("00000000-0000-0000-0000-000000000001"), 1, "MULTIPLE_CHOICE", "1.00");
        essay = question(UUID.fromString("00000000-0000-0000-0000-000000000002"), 2, "ESSAY", "10.00");

        submittedAttempt = attempt("SUBMITTED");
        answer(submittedAttempt, choice, "1.00");
        // At V11 an ungraded essay had to carry 0 because earned_points was NOT NULL DEFAULT 0.
        answer(submittedAttempt, essay, "0.00");

        gradedAttempt = attempt("GRADED");
        answer(gradedAttempt, choice, "1.00");
        answer(gradedAttempt, essay, "4.00");
    }

    private UUID question(UUID id, int order, String type, String points) {
        jdbc.update("INSERT INTO " + SCHEMA + ".assessment_questions (id, assessment_id, question_order, "
                + "question_type, content, points) VALUES (?, ?, ?, ?, 'Question', ?)",
                id, assessment, order, type, new BigDecimal(points));
        return id;
    }

    private UUID attempt(String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO " + SCHEMA + ".assessment_attempts (id, assessment_id, student_id, status, score) "
                + "VALUES (?, ?, ?, ?, 1.00)", id, assessment, student, status);
        return id;
    }

    private void answer(UUID attempt, UUID question, String earned) {
        jdbc.update("INSERT INTO " + SCHEMA + ".attempt_answers (id, attempt_id, question_id, answer_text, "
                + "earned_points) VALUES (?, ?, ?, 'text', ?)", UUID.randomUUID(), attempt, question,
                new BigDecimal(earned));
    }

    private BigDecimal earned(UUID attempt, UUID question) {
        return jdbc.queryForObject("SELECT earned_points FROM " + SCHEMA + ".attempt_answers "
                + "WHERE attempt_id = ? AND question_id = ?", BigDecimal.class, attempt, question);
    }

    private boolean columnExists(String table, String column) {
        return jdbc.queryForObject("SELECT count(*) FROM information_schema.columns WHERE table_schema = ? "
                + "AND table_name = ? AND column_name = ?", Integer.class, SCHEMA, table, column) == 1;
    }

    private boolean indexExists(String name) {
        return jdbc.queryForObject("SELECT count(*) FROM pg_indexes WHERE schemaname = ? AND indexname = ?",
                Integer.class, SCHEMA, name) == 1;
    }

    @Test
    void upgradingCleanVersion11DataAddsVersionsKeepsGradesAndMarksUngradedEssaysAsNull() throws Exception {
        flywayUpTo("11").migrate();
        seedVersion11Data();

        flywayUpTo("12").migrate();

        assertThat(columnExists("assessments", "version")).isTrue();
        assertThat(columnExists("assessment_attempts", "version")).isTrue();
        assertThat(columnExists("assessment_attempts", "deadline_at")).isTrue();
        // The essay of the SUBMITTED attempt becomes "not graded yet"; everything already graded is untouched.
        assertThat(earned(submittedAttempt, essay)).isNull();
        assertThat(earned(submittedAttempt, choice)).isEqualByComparingTo("1.00");
        assertThat(earned(gradedAttempt, essay)).isEqualByComparingTo("4.00");
        assertThat(earned(gradedAttempt, choice)).isEqualByComparingTo("1.00");
        // Existing rows start at version 0 and nothing else about them changes.
        assertThat(jdbc.queryForObject("SELECT version FROM " + SCHEMA + ".assessments WHERE id = ?", Long.class,
                assessment)).isZero();
        assertThat(jdbc.queryForObject("SELECT status FROM " + SCHEMA + ".assessment_attempts WHERE id = ?",
                String.class, submittedAttempt)).isEqualTo("SUBMITTED");
        // From now on a second question cannot take an order that is already used.
        assertThat(indexExists("uq_assessment_questions_order")).isTrue();
        assertThatThrownBy(() -> question(UUID.randomUUID(), 1, "ESSAY", "1.00")).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void upgradingVersion11DataWithDuplicateQuestionOrdersFailsAsAWholeAndLeavesTheDatabaseAtVersion11()
            throws Exception {
        flywayUpTo("11").migrate();
        seedVersion11Data();
        UUID duplicate = question(DUPLICATE_ID, 1, "ESSAY", "1.00"); // a second question that also claims order 1
        assertThat(jdbc.queryForList(FIND_DUPLICATE_ORDERS)).hasSize(1);

        // V12 does not remove duplicates, so building the unique index stops the migration.
        assertThatThrownBy(() -> flywayUpTo("12").migrate())
                .isInstanceOf(FlywayException.class)
                .hasMessageContaining("uq_assessment_questions_order");

        // PostgreSQL DDL is transactional: the version columns and the essay update of V12 were rolled back too, and
        // Flyway still reports version 11 as the current one.
        assertThat(flywayUpTo("12").info().current().getVersion().getVersion()).isEqualTo("11");
        assertThat(columnExists("assessments", "version")).isFalse();
        assertThat(columnExists("assessment_attempts", "deadline_at")).isFalse();
        assertThat(earned(submittedAttempt, essay)).isEqualByComparingTo("0.00");
        assertThat(indexExists("uq_assessment_questions_order")).isFalse();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM " + SCHEMA + ".assessment_questions WHERE id = ?",
                Integer.class, duplicate)).isEqualTo(1);
    }

    @Test
    void afterTheDuplicatesAreRemovedByHandTheSameUpgradeSucceeds() throws Exception {
        flywayUpTo("11").migrate();
        seedVersion11Data();
        UUID duplicate = question(DUPLICATE_ID, 1, "ESSAY", "1.00");
        assertThatThrownBy(() -> flywayUpTo("12").migrate()).isInstanceOf(FlywayException.class);

        // The manual clean-up an operator runs: keep the lowest id of every (assessment, order) group and delete the
        // others. It only works for duplicates nobody has answered yet; a duplicate that already has attempt answers
        // must be renumbered (UPDATE ... SET question_order = <free number>) instead of deleted.
        int removed = jdbc.update("DELETE FROM " + SCHEMA + ".assessment_questions WHERE id IN ("
                + "SELECT id FROM (SELECT id, row_number() OVER (PARTITION BY assessment_id, question_order "
                + "ORDER BY id) AS position FROM " + SCHEMA + ".assessment_questions) ranked WHERE position > 1)");
        assertThat(removed).isEqualTo(1);
        assertThat(jdbc.queryForList(FIND_DUPLICATE_ORDERS)).isEmpty();
        // The unanswered duplicate is the one removed; the two questions that carry answers are kept.
        assertThat(jdbc.queryForObject("SELECT count(*) FROM " + SCHEMA + ".assessment_questions WHERE id = ?",
                Integer.class, duplicate)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM " + SCHEMA + ".assessment_questions WHERE id IN (?, ?)",
                Integer.class, choice, essay)).isEqualTo(2);

        flywayUpTo("12").migrate();

        Map<String, Object> row = jdbc.queryForMap("SELECT count(*) AS questions FROM " + SCHEMA
                + ".assessment_questions WHERE assessment_id = ?", assessment);
        assertThat(((Number) row.get("questions")).intValue()).isEqualTo(2);
        assertThat(indexExists("uq_assessment_questions_order")).isTrue();
        assertThat(earned(submittedAttempt, essay)).isNull();
    }
}
