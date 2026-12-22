package com.project.online_platform.support;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import com.project.online_platform.shared.security.jwt.JwtUtils;

/**
 * Shared set-up for tests that call the real HTTP layer (real security chain, real JWT verification, real services and
 * repositories) against a real PostgreSQL, and look at the rows afterwards. Go equivalent: a test helper that starts
 * the real server on a scratch database, seeds rows with plain SQL and signs tokens with the real key.
 * <p>
 * Concrete subclasses must carry {@code @AutoConfigureMockMvc} themselves, exactly like
 * {@code AdminUserEndpointsPostgresTest}: that keeps every HTTP-level PostgreSQL test on the one Spring context that
 * is already cached for it, instead of building another application context (and another connection pool) per class.
 * <p>
 * Rows are created with random ids and removed by id after each test, so several test classes can share the database.
 */
public abstract class HttpPostgresTestBase extends PostgresIntegrationTest {

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected JwtUtils jwtUtils;
    protected static final Duration TIMEOUT = Duration.ofSeconds(30);

    private final List<UUID> users = new ArrayList<>();
    private final List<UUID> courses = new ArrayList<>();
    private final List<UUID> categories = new ArrayList<>();

    /**
     * Removes what the test seeded, children first. Attempts and questions go with their assessment
     * ({@code ON DELETE CASCADE}); the answers are deleted explicitly because they also reference the questions.
     */
    @AfterEach
    void removeSeededRows() {
        for (UUID course : courses) {
            jdbc.update("DELETE FROM attempt_answers WHERE attempt_id IN (SELECT a.id FROM assessment_attempts a "
                    + "JOIN assessments s ON s.id = a.assessment_id WHERE s.course_id = ?)", course);
            jdbc.update("DELETE FROM assessments WHERE course_id = ?", course);
            jdbc.update("DELETE FROM enrolments WHERE course_id = ?", course);
            jdbc.update("DELETE FROM course_team_members WHERE course_id = ?", course);
            jdbc.update("DELETE FROM courses WHERE id = ?", course);
        }
        for (UUID category : categories) {
            jdbc.update("DELETE FROM categories WHERE id = ?", category);
        }
        for (UUID user : users) {
            jdbc.update("DELETE FROM assessment_attempts WHERE student_id = ?", user);
            jdbc.update("DELETE FROM user_preferences WHERE user_id = ?", user);
            jdbc.update("DELETE FROM users WHERE id = ?", user);
        }
        courses.clear();
        categories.clear();
        users.clear();
    }

    protected UUID seedUser() {
        UUID id = UUID.randomUUID();
        String token = id.toString().replace("-", "").substring(0, 16);
        jdbc.update("INSERT INTO users (id, username, email, display_name, password_hash) VALUES (?, ?, ?, ?, ?)",
                id, "u" + token, "u" + token + "@example.test", "Test " + token, "not-a-real-hash");
        users.add(id);
        return id;
    }

    /** A PUBLISHED course owned by {@code owner} (the owner holds COURSE_ADMIN in it). */
    protected UUID seedCourse(UUID owner) {
        UUID category = UUID.randomUUID();
        jdbc.update("INSERT INTO categories (id, title, status, slug, created_at, created_by) "
                + "VALUES (?, ?, 'PUBLIC', ?, ?, ?)", category, "Category " + category, "category-" + category,
                OffsetDateTime.now(), owner);
        categories.add(category);
        UUID course = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now();
        jdbc.update("INSERT INTO courses (id, category_id, instructor_id, title, slug, level, status, created_at, "
                + "updated_at) VALUES (?, ?, ?, ?, ?, 'BEGINNER', 'PUBLISHED', ?, ?)",
                course, category, owner, "Course " + course, "course-" + course, now, now);
        courses.add(course);
        return course;
    }

    protected void enrol(UUID user, UUID course) {
        jdbc.update("INSERT INTO enrolments (id, user_id, course_id, status, enrolled_at) "
                + "VALUES (?, ?, ?, 'ACTIVE', now())", UUID.randomUUID(), user, course);
    }

    /** A teaching assistant of the course; {@code canGrade} is the per-assistant grading flag. */
    protected void addAssistant(UUID course, UUID user, UUID addedBy, boolean canGrade) {
        jdbc.update("INSERT INTO course_team_members (id, course_id, user_id, can_grade, added_by, added_at, "
                + "updated_at) VALUES (?, ?, ?, ?, ?, now(), now())", UUID.randomUUID(), course, user, canGrade, addedBy);
    }

    /** A PUBLISHED assessment of the course; question rows are added with {@link #seedQuestion}. */
    protected UUID seedAssessment(UUID course, UUID createdBy, String mode, Integer maxAttempts,
            Integer timeLimitMinutes) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO assessments (id, course_id, title, mode, status, time_limit_minutes, max_attempts, "
                + "created_by) VALUES (?, ?, 'Quiz', ?, 'PUBLISHED', ?, ?, ?)",
                id, course, mode, timeLimitMinutes, maxAttempts, createdBy);
        return id;
    }

    /** Adds a question and keeps {@code assessments.total_points} equal to the sum of the points. */
    protected UUID seedQuestion(UUID assessment, int order, String type, String correctAnswer, String points) {
        UUID id = UUID.randomUUID();
        String options = "MULTIPLE_CHOICE".equals(type) ? "[\"A\",\"B\"]" : null;
        jdbc.update("INSERT INTO assessment_questions (id, assessment_id, question_order, question_type, content, "
                + "options_json, correct_answer, points) VALUES (?, ?, ?, ?, 'Question', ?, ?, ?)",
                id, assessment, order, type, options, correctAnswer, new BigDecimal(points));
        jdbc.update("UPDATE assessments SET total_points = (SELECT sum(points) FROM assessment_questions "
                + "WHERE assessment_id = ?) WHERE id = ?", assessment, assessment);
        return id;
    }

    protected int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    /** A real signed access token of a plain user (platform role USER, session version 0). */
    protected String bearer(UUID user) {
        return "Bearer " + jwtUtils.generateAccessToken(user, "someone@example.test", List.of("USER"), 0);
    }
}
