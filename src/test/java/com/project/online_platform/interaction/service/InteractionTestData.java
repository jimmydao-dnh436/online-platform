package com.project.online_platform.interaction.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Inserts the minimum rows the Interaction tables need through real foreign keys (users, category, course), with
 * plain SQL so the PostgreSQL tests do not depend on other modules' services. Use only on a disposable database.
 */
final class InteractionTestData {

    private final JdbcTemplate jdbc;
    private final List<UUID> users = new ArrayList<>();
    private final List<UUID> courses = new ArrayList<>();
    private UUID categoryId;

    InteractionTestData(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    UUID user() {
        UUID id = UUID.randomUUID();
        String name = "u" + id.toString().replace("-", "").substring(0, 12);
        jdbc.update("INSERT INTO users (id, username, email, display_name, password_hash) VALUES (?, ?, ?, ?, 'x')",
                id, name, name + "@example.test", name);
        users.add(id);
        return id;
    }

    List<UUID> users(int count) {
        List<UUID> created = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            created.add(user());
        }
        return created;
    }

    UUID course(UUID instructorId) {
        if (categoryId == null) {
            categoryId = UUID.randomUUID();
            jdbc.update("INSERT INTO categories (id, title, status, slug, created_at, created_by) "
                    + "VALUES (?, 'Test', 'PUBLIC', ?, now(), ?)", categoryId, "cat-" + categoryId, instructorId);
        }
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO courses (id, category_id, instructor_id, title, slug, level, status, created_at, "
                + "updated_at) VALUES (?, ?, ?, 'Course', ?, 'BEGINNER', 'PUBLISHED', now(), now())",
                id, categoryId, instructorId, "course-" + id);
        courses.add(id);
        return id;
    }

    void enrol(UUID userId, UUID courseId) {
        jdbc.update("INSERT INTO enrolments (id, user_id, course_id, status, enrolled_at) "
                + "VALUES (?, ?, ?, 'ACTIVE', now())", UUID.randomUUID(), userId, courseId);
    }

    void lock(UUID userId) {
        jdbc.update("UPDATE users SET status = 'LOCKED' WHERE id = ?", userId);
    }

    UUID reminder(UUID courseId, UUID createdBy, String title, Instant dueAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO deadline_reminders (id, course_id, created_by, title, due_at, created_at) "
                + "VALUES (?, ?, ?, ?, ?, now())", id, courseId, createdBy, title, Timestamp.from(dueAt));
        return id;
    }

    /** Removes everything this object created, children first. */
    void cleanUp() {
        jdbc.execute("DELETE FROM notifications");
        jdbc.execute("DELETE FROM deadline_reminders");
        jdbc.execute("DELETE FROM course_announcements");
        for (UUID course : courses) {
            jdbc.update("DELETE FROM courses WHERE id = ?", course);
        }
        if (categoryId != null) {
            jdbc.update("DELETE FROM categories WHERE id = ?", categoryId);
        }
        for (UUID user : users) {
            jdbc.update("DELETE FROM users WHERE id = ?", user);
        }
        users.clear();
        courses.clear();
        categoryId = null;
    }
}
