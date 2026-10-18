package com.project.online_platform.learning.entity;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

/**
 * Table {@code lesson_progress}. Position rules:
 * <ul>
 * <li>online (UC-LRN-04): the newest position by time is kept, so a learner who rewinds resumes there;</li>
 * <li>offline synchronisation (UC-OFF-06, BR-OFF-02): the furthest position wins;</li>
 * <li>the furthest position ever reached only grows; completion is never reverted (BR-OFF-02).</li>
 * </ul>
 */
@Entity
@Table(name = "lesson_progress",
        uniqueConstraints = @UniqueConstraint(name = "uk_lesson_progress_enrolment_lesson",
                columnNames = { "enrolment_id", "lesson_id" }))
public class LessonProgressEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "enrolment_id", nullable = false)
    private UUID enrolmentId;

    @Column(name = "lesson_id", nullable = false)
    private UUID lessonId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private LessonProgressStatus status;

    @Column(name = "position_seconds")
    private Integer positionSeconds;

    @Column(name = "position_percent")
    private Integer positionPercent;

    @Column(name = "furthest_seconds")
    private Integer furthestSeconds;

    @Column(name = "furthest_percent")
    private Integer furthestPercent;

    @Column(name = "position_recorded_at")
    private Instant positionRecordedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected LessonProgressEntity() {
        // JPA
    }

    public static LessonProgressEntity start(UUID enrolmentId, UUID lessonId, Instant now) {
        LessonProgressEntity p = new LessonProgressEntity();
        p.id = UUID.randomUUID();
        p.enrolmentId = Objects.requireNonNull(enrolmentId);
        p.lessonId = Objects.requireNonNull(lessonId);
        p.status = LessonProgressStatus.IN_PROGRESS;
        p.updatedAt = now;
        return p;
    }

    /**
     * Online position update: the newest wins.
     *
     * @return {@code false} when the update is older than the stored one and was ignored
     */
    public boolean applyLatest(Integer seconds, Integer percent, Instant recordedAt, Instant now) {
        growFurthest(seconds, percent);
        updatedAt = now;
        if (positionRecordedAt != null && recordedAt.isBefore(positionRecordedAt)) {
            return false;
        }
        setPosition(seconds, percent, recordedAt);
        return true;
    }

    /**
     * Offline position update (BR-OFF-02): the furthest position wins.
     *
     * @return {@code false} when the stored position is already further and nothing changed
     */
    public boolean applyFurthest(Integer seconds, Integer percent, Instant recordedAt, Instant now) {
        growFurthest(seconds, percent);
        updatedAt = now;
        boolean further = (seconds != null && (positionSeconds == null || seconds > positionSeconds))
                || (percent != null && (positionPercent == null || percent > positionPercent));
        if (!further) {
            return false;
        }
        setPosition(seconds, percent,
                positionRecordedAt == null || recordedAt.isAfter(positionRecordedAt) ? recordedAt : positionRecordedAt);
        return true;
    }

    /** @return {@code true} if this call completed the lesson, {@code false} if it already was. */
    public boolean markCompleted(Instant at) {
        if (status == LessonProgressStatus.COMPLETED) {
            return false;
        }
        status = LessonProgressStatus.COMPLETED;
        completedAt = at;
        updatedAt = at;
        return true;
    }

    public boolean isCompleted() {
        return status == LessonProgressStatus.COMPLETED;
    }

    private void growFurthest(Integer seconds, Integer percent) {
        if (seconds != null) {
            furthestSeconds = furthestSeconds == null ? seconds : Math.max(furthestSeconds, seconds);
        }
        if (percent != null) {
            furthestPercent = furthestPercent == null ? percent : Math.max(furthestPercent, percent);
        }
    }

    private void setPosition(Integer seconds, Integer percent, Instant recordedAt) {
        if (seconds != null) {
            positionSeconds = seconds;
        }
        if (percent != null) {
            positionPercent = percent;
        }
        positionRecordedAt = recordedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getEnrolmentId() {
        return enrolmentId;
    }

    public UUID getLessonId() {
        return lessonId;
    }

    public LessonProgressStatus getStatus() {
        return status;
    }

    public Integer getPositionSeconds() {
        return positionSeconds;
    }

    public Integer getPositionPercent() {
        return positionPercent;
    }

    public Integer getFurthestSeconds() {
        return furthestSeconds;
    }

    public Integer getFurthestPercent() {
        return furthestPercent;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
