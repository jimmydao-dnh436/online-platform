package com.project.online_platform.interaction.entity;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/**
 * A deadline chosen by the course team. A scheduled job tells enrolled learners 24 hours before it
 * (FR-INT-09). The Assessment module may populate the same table later.
 */
@Entity
@Table(name = "deadline_reminders", indexes = {
        @Index(name = "idx_deadline_reminders_due", columnList = "reminded_at, due_at")
})
public class DeadlineReminderEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "course_id", nullable = false)
    private UUID courseId;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "due_at", nullable = false)
    private Instant dueAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "reminded_at")
    private Instant remindedAt;

    /** Set by the reminder job's atomic claim (see DeadlineReminderClaims); the job never loads this entity. */
    @Column(name = "claimed_at")
    private Instant claimedAt;

    protected DeadlineReminderEntity() {
        // JPA
    }

    public static DeadlineReminderEntity create(UUID courseId, UUID createdBy, String title, Instant dueAt,
            Instant now) {
        DeadlineReminderEntity reminder = new DeadlineReminderEntity();
        reminder.id = UUID.randomUUID();
        reminder.courseId = Objects.requireNonNull(courseId);
        reminder.createdBy = Objects.requireNonNull(createdBy);
        reminder.title = Objects.requireNonNull(title);
        reminder.dueAt = Objects.requireNonNull(dueAt);
        reminder.createdAt = now;
        return reminder;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCourseId() {
        return courseId;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public String getTitle() {
        return title;
    }

    public Instant getDueAt() {
        return dueAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getRemindedAt() {
        return remindedAt;
    }

    public Instant getClaimedAt() {
        return claimedAt;
    }
}
