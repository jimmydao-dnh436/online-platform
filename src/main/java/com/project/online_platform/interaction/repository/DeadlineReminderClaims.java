package com.project.online_platform.interaction.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Native SQL the deadline-reminder job needs and JPQL cannot express: an atomic claim ({@code UPDATE ... RETURNING}
 * over a {@code FOR UPDATE SKIP LOCKED} sub-select) and an idempotent bulk insert ({@code ON CONFLICT DO NOTHING}).
 * <p>
 * {@link JdbcTemplate} joins the transaction that {@code JpaTransactionManager} opened, so these statements commit
 * or roll back together with whatever the caller does through JPA. Go equivalent: {@code db.ExecContext(ctx, ...)}
 * on the same {@code *sql.Tx}.
 */
@Repository
public class DeadlineReminderClaims {

    /** What the job needs from a claimed row; not the JPA entity, so the claim stays a single statement. */
    public record ClaimedReminder(UUID id, UUID courseId, String title, Instant dueAt) {
    }

    private final JdbcTemplate jdbc;

    public DeadlineReminderClaims(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Claims up to {@code limit} reminders that are due inside {@code [now, until]}, were never completed, and are
     * not held by a live claim (no claim, or a claim older than {@code staleBefore}).
     * <p>
     * The sub-select locks the candidate rows with {@code FOR UPDATE SKIP LOCKED}: a row that a concurrent scan has
     * already locked is skipped instead of waited for, so concurrent scans get disjoint sets. The outer UPDATE sets
     * {@code claimed_at} and returns the rows it changed, in the same statement. Call it in its own short transaction
     * so the claim becomes visible to other instances before any notification work starts.
     */
    public List<ClaimedReminder> claimDue(Instant now, Instant until, Instant staleBefore, int limit) {
        return jdbc.query("""
                UPDATE deadline_reminders
                   SET claimed_at = ?
                 WHERE id IN (SELECT id
                                FROM deadline_reminders
                               WHERE reminded_at IS NULL
                                 AND due_at >= ? AND due_at <= ?
                                 AND (claimed_at IS NULL OR claimed_at < ?)
                               ORDER BY due_at
                               LIMIT ?
                                 FOR UPDATE SKIP LOCKED)
                RETURNING id, course_id, title, due_at
                """,
                (rs, row) -> new ClaimedReminder(rs.getObject("id", UUID.class), rs.getObject("course_id", UUID.class),
                        rs.getString("title"), rs.getTimestamp("due_at").toInstant()),
                Timestamp.from(now), Timestamp.from(now), Timestamp.from(until), Timestamp.from(staleBefore), limit);
    }

    /** Marks the reminder as fully delivered; false when it was already marked. */
    public boolean markReminded(UUID reminderId, Instant now) {
        return jdbc.update("UPDATE deadline_reminders SET reminded_at = ? WHERE id = ? AND reminded_at IS NULL",
                Timestamp.from(now), reminderId) == 1;
    }

    /**
     * Inserts one DEADLINE_REMINDER notification per user, skipping users who already have one for this reminder
     * (the partial unique index {@code uk_notifications_deadline_reminder}). Safe to repeat after a crash.
     *
     * @return how many notifications were really inserted
     */
    public int insertNotifications(Collection<UUID> userIds, UUID reminderId, String title, String message,
            String link, Instant now) {
        if (userIds.isEmpty()) {
            return 0;
        }
        List<UUID> users = List.copyOf(userIds);
        int[][] perBatch = jdbc.batchUpdate("""
                INSERT INTO notifications (id, user_id, type, title, message, link, reference_id, created_at)
                VALUES (?, ?, 'DEADLINE_REMINDER', ?, ?, ?, ?, ?)
                ON CONFLICT (user_id, reference_id) WHERE type = 'DEADLINE_REMINDER' DO NOTHING
                """, users, users.size(), (ps, userId) -> {
                    ps.setObject(1, UUID.randomUUID());
                    ps.setObject(2, userId);
                    ps.setString(3, title);
                    ps.setString(4, message);
                    ps.setString(5, link);
                    ps.setObject(6, reminderId);
                    ps.setTimestamp(7, Timestamp.from(now));
                });
        int inserted = 0;
        for (int[] counts : perBatch) {
            for (int count : counts) {
                // The PostgreSQL driver reports 1 for an inserted row and 0 for a row skipped by DO NOTHING.
                inserted += Math.max(count, 0);
            }
        }
        return inserted;
    }
}
