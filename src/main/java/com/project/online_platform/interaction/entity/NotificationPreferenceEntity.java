package com.project.online_platform.interaction.entity;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Notification choices of one user (FR-INT-10). Missing row means every channel is on. */
@Entity
@Table(name = "notification_preferences")
public class NotificationPreferenceEntity {

    @Id
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "in_app_enabled", nullable = false)
    private boolean inAppEnabled;

    @Column(name = "email_enabled", nullable = false)
    private boolean emailEnabled;

    @Column(name = "deadline_reminders_enabled", nullable = false)
    private boolean deadlineRemindersEnabled;

    @Column(name = "course_announcements_enabled", nullable = false)
    private boolean courseAnnouncementsEnabled;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected NotificationPreferenceEntity() {
        // JPA
    }

    public static NotificationPreferenceEntity defaults(UUID userId, Instant now) {
        NotificationPreferenceEntity preferences = new NotificationPreferenceEntity();
        preferences.userId = Objects.requireNonNull(userId);
        preferences.inAppEnabled = true;
        preferences.emailEnabled = true;
        preferences.deadlineRemindersEnabled = true;
        preferences.courseAnnouncementsEnabled = true;
        preferences.updatedAt = now;
        return preferences;
    }

    public void update(boolean inAppEnabled, boolean emailEnabled, boolean deadlineRemindersEnabled,
            boolean courseAnnouncementsEnabled, Instant now) {
        this.inAppEnabled = inAppEnabled;
        this.emailEnabled = emailEnabled;
        this.deadlineRemindersEnabled = deadlineRemindersEnabled;
        this.courseAnnouncementsEnabled = courseAnnouncementsEnabled;
        this.updatedAt = now;
    }

    public UUID getUserId() {
        return userId;
    }

    public boolean isInAppEnabled() {
        return inAppEnabled;
    }

    public boolean isEmailEnabled() {
        return emailEnabled;
    }

    public boolean isDeadlineRemindersEnabled() {
        return deadlineRemindersEnabled;
    }

    public boolean isCourseAnnouncementsEnabled() {
        return courseAnnouncementsEnabled;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
