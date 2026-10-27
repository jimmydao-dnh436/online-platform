package com.project.online_platform.learning.entity;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.project.online_platform.learning.EnrolmentStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

/** Table {@code enrolments}. One row per (user, course), never deleted: leaving sets DROPPED (OQ-05). */
@Entity
@Table(name = "enrolments",
        uniqueConstraints = @UniqueConstraint(name = "uk_enrolments_user_course", columnNames = { "user_id", "course_id" }),
        indexes = {
                @Index(name = "idx_enrolments_user_status", columnList = "user_id, status"),
                @Index(name = "idx_enrolments_course_status", columnList = "course_id, status")
        })
public class EnrolmentEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "course_id", nullable = false)
    private UUID courseId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private EnrolmentStatus status;

    @Column(name = "progress_percent", nullable = false)
    private int progressPercent;

    @Column(name = "completed_lessons", nullable = false)
    private int completedLessons;

    @Column(name = "total_lessons", nullable = false)
    private int totalLessons;

    @Column(name = "last_lesson_id")
    private UUID lastLessonId;

    @Column(name = "last_accessed_at")
    private Instant lastAccessedAt;

    @Column(name = "enrolled_at", nullable = false)
    private Instant enrolledAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "left_at")
    private Instant leftAt;

    /** Optimistic locking; {@code null} until the first insert, which also tells Spring Data the row is new. */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected EnrolmentEntity() {
        // JPA
    }

    public static EnrolmentEntity enrol(UUID userId, UUID courseId, int totalLessons, Instant now) {
        EnrolmentEntity e = new EnrolmentEntity();
        e.id = UUID.randomUUID();
        e.userId = Objects.requireNonNull(userId);
        e.courseId = Objects.requireNonNull(courseId);
        e.status = EnrolmentStatus.ACTIVE;
        e.totalLessons = totalLessons;
        e.enrolledAt = now;
        return e;
    }

    /** FR-LRN-02: leave the course; progress is kept (OQ-05). */
    public void leave(Instant now) {
        if (status == EnrolmentStatus.DROPPED) {
            throw new IllegalStateException("already left");
        }
        status = EnrolmentStatus.DROPPED;
        leftAt = now;
    }

    /** Enrol again after leaving; the caller recalculates progress afterwards. */
    public void reEnrol(Instant now) {
        if (status != EnrolmentStatus.DROPPED) {
            throw new IllegalStateException("only a dropped enrolment can be re-activated");
        }
        status = EnrolmentStatus.ACTIVE;
        leftAt = null;
        completedAt = null;
        enrolledAt = now;
    }

    /** UC-LRN-04: remember the last lesson opened. An older time never overwrites a newer one (BR-OFF-04). */
    public void recordAccess(UUID lessonId, Instant at) {
        if (lastAccessedAt == null || !at.isBefore(lastAccessedAt)) {
            lastLessonId = lessonId;
            lastAccessedAt = at;
        }
    }

    /**
     * BR-LRN-01 progress and FR-LRN-10 completion.
     *
     * @return {@code true} when this call completed the course
     */
    public boolean applyProgress(int completed, int total, Instant now) {
        completedLessons = completed;
        totalLessons = total;
        progressPercent = ProgressMath.percent(completed, total);
        if (status == EnrolmentStatus.ACTIVE && total > 0 && completed >= total) {
            status = EnrolmentStatus.COMPLETED;
            completedAt = now;
            return true;
        }
        return false;
    }

    /** ACTIVE and COMPLETED learners may open lessons; a learner who left may not (FR-LRN-11). */
    public boolean grantsAccess() {
        return status != EnrolmentStatus.DROPPED;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getCourseId() {
        return courseId;
    }

    public EnrolmentStatus getStatus() {
        return status;
    }

    public int getProgressPercent() {
        return progressPercent;
    }

    public int getCompletedLessons() {
        return completedLessons;
    }

    public int getTotalLessons() {
        return totalLessons;
    }

    public UUID getLastLessonId() {
        return lastLessonId;
    }

    public Instant getLastAccessedAt() {
        return lastAccessedAt;
    }

    public Instant getEnrolledAt() {
        return enrolledAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getLeftAt() {
        return leftAt;
    }
}
