package com.project.online_platform.course.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * A non-owner member of a course team. The owner is not stored here: it remains in
 * {@code courses.instructor_id}, so there is exactly one source of truth for ownership.
 */
@Entity
@Table(
    name = "course_team_members",
    uniqueConstraints = @UniqueConstraint(columnNames = {"course_id", "user_id"})
)
public class CourseTeamMember {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "course_id", nullable = false)
    private UUID courseId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "can_grade", nullable = false)
    private boolean canGrade;

    @Column(name = "added_by", nullable = false)
    private UUID addedBy;

    @Column(name = "added_at", nullable = false, updatable = false)
    private Instant addedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CourseTeamMember() {
    }

    public CourseTeamMember(UUID courseId, UUID userId, boolean canGrade, UUID addedBy) {
        this.courseId = courseId;
        this.userId = userId;
        this.canGrade = canGrade;
        this.addedBy = addedBy;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.addedAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getCourseId() {
        return courseId;
    }

    public void setCourseId(UUID courseId) {
        this.courseId = courseId;
    }

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID userId) {
        this.userId = userId;
    }

    public boolean isCanGrade() {
        return canGrade;
    }

    public void setCanGrade(boolean canGrade) {
        this.canGrade = canGrade;
    }

    public UUID getAddedBy() {
        return addedBy;
    }

    public void setAddedBy(UUID addedBy) {
        this.addedBy = addedBy;
    }

    public Instant getAddedAt() {
        return addedAt;
    }

    public void setAddedAt(Instant addedAt) {
        this.addedAt = addedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
