package com.project.online_platform.interaction.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Idempotent notification insert for the event listeners. JPA {@code save()} would throw on a duplicate key and
 * roll the listener back, which makes Spring Modulith redeliver the event forever; {@code ON CONFLICT DO NOTHING}
 * turns a replay into a no-op instead.
 */
@Repository
public class NotificationInserts {

    private final JdbcTemplate jdbc;

    public NotificationInserts(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Inserts the notification unless the user already has one with the same {@code dedupKey}.
     *
     * @return true when a row was inserted, false when it was a replay
     */
    public boolean insertOnce(UUID userId, String type, String title, String message, String link, UUID referenceId,
            String dedupKey, Instant now) {
        return jdbc.update("""
                INSERT INTO notifications (id, user_id, type, title, message, link, reference_id, created_at, dedup_key)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (user_id, dedup_key) WHERE dedup_key IS NOT NULL DO NOTHING
                """, UUID.randomUUID(), userId, type, title, message, link, referenceId, Timestamp.from(now),
                dedupKey) == 1;
    }
}
