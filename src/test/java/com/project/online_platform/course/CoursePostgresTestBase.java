package com.project.online_platform.course;

import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.project.online_platform.support.PostgresIntegrationTest;

/**
 * Shared set-up for the Course tests that run on a real PostgreSQL: seeds users, categories and courses with plain
 * SQL, removes everything it created after each test, and offers a way to hold a transaction open while another
 * thread is provably blocked on it.
 * <p>
 * The database is shared by several test classes, so nothing here truncates a table: every row is created with a
 * random id or name and deleted by id (courses by their owner, which also removes their sections, lessons and team
 * rows through {@code ON DELETE CASCADE}).
 */
public abstract class CoursePostgresTestBase extends PostgresIntegrationTest {

    protected static final Duration TIMEOUT = Duration.ofSeconds(30);

    @Autowired
    protected PlatformTransactionManager transactionManager;

    private final List<UUID> users = new ArrayList<>();
    private final List<UUID> categories = new ArrayList<>();

    /** Order matters: courses reference categories and users, categories reference users. */
    @AfterEach
    void removeSeededRows() {
        for (UUID user : users) {
            // A category created or changed through the service publishes an audit event that the Administration
            // listener stores after commit with this user as actor. Let it finish, then drop what it wrote, or the
            // audit row (foreign key to users) would block the user delete or arrive after it.
            await().atMost(TIMEOUT).until(() -> jdbc.queryForObject("SELECT count(*) FROM event_publication "
                    + "WHERE completion_date IS NULL AND serialized_event LIKE ?", Integer.class,
                    "%" + user + "%") == 0);
            jdbc.update("DELETE FROM event_publication WHERE serialized_event LIKE ?", "%" + user + "%");
            jdbc.update("DELETE FROM audit_entry_details WHERE audit_entry_id IN "
                    + "(SELECT id FROM audit_entries WHERE actor_id = ?)", user);
            jdbc.update("DELETE FROM audit_entries WHERE actor_id = ?", user);
        }
        for (UUID user : users) {
            jdbc.update("DELETE FROM course_team_members WHERE user_id = ?", user);
            jdbc.update("DELETE FROM courses WHERE instructor_id = ?", user);
        }
        for (UUID category : categories) {
            jdbc.update("DELETE FROM courses WHERE category_id = ?", category);
            jdbc.update("DELETE FROM categories WHERE id = ?", category);
        }
        for (UUID user : users) {
            // Categories made through the service by a seeded admin carry that admin as creator.
            jdbc.update("DELETE FROM categories WHERE created_by = ?", user);
            jdbc.update("DELETE FROM users WHERE id = ?", user);
        }
    }

    protected UUID seedUser() {
        UUID id = UUID.randomUUID();
        String token = id.toString().replace("-", "").substring(0, 16);
        // username must match ^[A-Za-z0-9_.-]{3,30}$ (V1); e-mail and username are unique among live users.
        jdbc.update("INSERT INTO users (id, username, email, display_name, password_hash) VALUES (?, ?, ?, ?, ?)",
                id, "u" + token, "u" + token + "@example.test", "Test " + token, "not-a-real-hash");
        users.add(id);
        return id;
    }

    protected UUID seedCategory(UUID createdBy, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO categories (id, title, status, slug, created_at, created_by) VALUES (?, ?, ?, ?, ?, ?)",
                id, "Category " + id, status, "category-" + id, OffsetDateTime.now(), createdBy);
        categories.add(id);
        return id;
    }

    protected UUID seedCourse(UUID owner, UUID categoryId, String title, String slug, String status) {
        UUID id = UUID.randomUUID();
        insertCourse(jdbc, id, owner, categoryId, title, slug, status);
        return id;
    }

    protected static void insertCourse(JdbcTemplate jdbc, UUID id, UUID owner,
            UUID categoryId, String title, String slug, String status) {
        OffsetDateTime now = OffsetDateTime.now();
        jdbc.update("INSERT INTO courses (id, category_id, instructor_id, title, slug, level, status, created_at, "
                        + "updated_at) VALUES (?, ?, ?, ?, ?, 'BEGINNER', ?, ?, ?)",
                id, categoryId, owner, title, slug, status, now, now);
    }

    /** Adds one section holding one lesson with a material URL, which is what publishing requires. */
    protected void seedPublishableContent(UUID courseId) {
        UUID sectionId = UUID.randomUUID();
        jdbc.update("INSERT INTO sections (id, course_id, title, position) VALUES (?, ?, 'Chapter', 1)",
                sectionId, courseId);
        jdbc.update("INSERT INTO lessons (id, id_section, title, content_type, content_url, duration_seconds, "
                        + "position) VALUES (?, ?, 'Lesson', 'VIDEO', 'https://example.test/v.mp4', 60, 1)",
                UUID.randomUUID(), sectionId);
    }

    protected long versionOf(UUID courseId) {
        return jdbc.queryForObject("SELECT version FROM courses WHERE id = ?", Long.class, courseId);
    }

    protected int countCourses(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    /**
     * Number of database sessions in this database that are waiting for a lock while running a statement that
     * contains {@code statementFragment} (compared in lower case). Lets a test know that another thread is really
     * blocked on a lock instead of guessing with a sleep.
     */
    protected int sessionsWaitingForLockOn(String statementFragment) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM pg_stat_activity
                WHERE datname = current_database() AND wait_event_type = 'Lock'
                  AND pid <> pg_backend_pid() AND lower(query) LIKE ?
                """, Integer.class, "%" + statementFragment.toLowerCase() + "%");
    }

    /**
     * Runs {@code work} in a transaction, then keeps that transaction open until {@code blockedStatement} shows up
     * as waiting for a lock (polled with a deadline, no fixed sleep), then commits. The caller starts the competing
     * thread inside {@code work} after the lock is taken, so the order of events is fixed: lock held, competitor
     * blocked, commit.
     *
     * @param work                 runs inside the transaction; take the lock and start the competitor here
     * @param blockedStatementPart lower-case fragment of the competitor's SQL that must be seen waiting
     */
    protected void holdLockUntilCompetitorWaits(Runnable work, String blockedStatementPart) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            work.run();
            await().atMost(TIMEOUT).pollInterval(Duration.ofMillis(20))
                    .until(() -> sessionsWaitingForLockOn(blockedStatementPart) > 0);
        });
    }
}
