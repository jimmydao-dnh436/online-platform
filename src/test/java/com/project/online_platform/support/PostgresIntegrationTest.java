package com.project.online_platform.support;

import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Base class for tests that need the whole application running on a real PostgreSQL: Flyway builds the schema
 * from {@code db/migration}, and the real services, repositories and transaction manager are used.
 * <p>
 * The tests are skipped when {@code DB_URL} is not set, so {@code ./mvnw test} stays green on a machine without a
 * database (same gate as {@code AuthFlowIntegrationTest}). Point {@code DB_URL}, {@code DB_USERNAME} and
 * {@code DB_PASSWORD} at a disposable database only: subclasses may truncate tables.
 * <p>
 * There is deliberately no class-level {@code @Transactional}: a test-wide transaction that rolls back would hide
 * what these tests exist to check (commit visibility, locking, after-commit listeners). Subclasses clean up
 * the rows they create themselves.
 * <p>
 * The gate is a custom condition and not {@code @EnabledIfEnvironmentVariable}: that annotation is not
 * {@code @Inherited}, so on a base class it would silently not apply to the subclasses, whereas
 * {@code @ExtendWith} is inherited.
 */
@SpringBootTest
@ExtendWith(PostgresIntegrationTest.DbUrlCondition.class)
public abstract class PostgresIntegrationTest {

    /** Plain SQL access for set-up, clean-up and assertions on what was really stored. */
    @Autowired
    protected JdbcTemplate jdbc;

    /** Disables the test class unless {@code DB_URL} is a non-blank environment variable. */
    static class DbUrlCondition implements ExecutionCondition {

        @Override
        public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
            String url = System.getenv("DB_URL");
            if (url == null || url.isBlank()) {
                return ConditionEvaluationResult.disabled("DB_URL is not set, so no PostgreSQL test database is configured");
            }
            return ConditionEvaluationResult.enabled("DB_URL is set");
        }
    }
}
