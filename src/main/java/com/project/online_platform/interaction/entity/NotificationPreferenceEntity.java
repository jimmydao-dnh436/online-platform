package com.project.online_platform.interaction.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Table {@code notification_preferences}: one row per user who changed something (V21). A user without a row has the
 * defaults of {@link #defaultsFor}. The entity is read-only on purpose: every write goes through the atomic upsert
 * in {@code NotificationPreferenceRepository}, so two first writes of a new user cannot collide on the key.
 */
@Entity
@Table(name = "notification_preferences")
public class NotificationPreferenceEntity {

    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "deadline_reminders", nullable = false, updatable = false)
    private boolean deadlineReminders;

    @Column(name = "course_announcements", nullable = false, updatable = false)
    private boolean courseAnnouncements;

    @Column(name = "email_enabled", nullable = false, updatable = false)
    private boolean emailEnabled;

    @Column(name = "updated_at", nullable = false, updatable = false)
    private Instant updatedAt;

    protected NotificationPreferenceEntity() {
        // JPA
    }

    /** What a user without a row gets: both notification types on, email off. Never stored. */
    public static NotificationPreferenceEntity defaultsFor(UUID userId) {
        return of(userId, true, true, false);
    }

    /** A value in memory (the database is only written by the upsert); used for the defaults and by tests. */
    public static NotificationPreferenceEntity of(UUID userId, boolean deadlineReminders, boolean courseAnnouncements,
            boolean emailEnabled) {
        NotificationPreferenceEntity value = new NotificationPreferenceEntity();
        value.userId = userId;
        value.deadlineReminders = deadlineReminders;
        value.courseAnnouncements = courseAnnouncements;
        value.emailEnabled = emailEnabled;
        return value;
    }

    public UUID getUserId() {
        return userId;
    }

    public boolean isDeadlineReminders() {
        return deadlineReminders;
    }

    public boolean isCourseAnnouncements() {
        return courseAnnouncements;
    }

    public boolean isEmailEnabled() {
        return emailEnabled;
    }

    /** {@code null} for the defaults of a user without a row. */
    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
