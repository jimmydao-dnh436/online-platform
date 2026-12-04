package com.project.online_platform.interaction.entity;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** A comment or a reply in a lesson discussion (FR-INT-01, FR-INT-02). */
@Entity
@Table(name = "comments", indexes = {
        @Index(name = "idx_comments_lesson_created", columnList = "lesson_id, created_at"),
        @Index(name = "idx_comments_parent", columnList = "parent_id"),
        @Index(name = "idx_comments_author", columnList = "author_id")
})
public class CommentEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "lesson_id", nullable = false)
    private UUID lessonId;

    @Column(name = "course_id", nullable = false)
    private UUID courseId;

    @Column(name = "author_id", nullable = false)
    private UUID authorId;

    /** Null for a root comment; the root comment id for a reply (only one level of replies). */
    @Column(name = "parent_id")
    private UUID parentId;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private CommentStatus status;

    @Column(name = "edited", nullable = false)
    private boolean edited;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "removed_at")
    private Instant removedAt;

    @Column(name = "removed_by")
    private UUID removedBy;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected CommentEntity() {
        // JPA
    }

    public static CommentEntity post(UUID lessonId, UUID courseId, UUID authorId, UUID parentId, String content,
            Instant now) {
        CommentEntity comment = new CommentEntity();
        comment.id = UUID.randomUUID();
        comment.lessonId = Objects.requireNonNull(lessonId);
        comment.courseId = Objects.requireNonNull(courseId);
        comment.authorId = Objects.requireNonNull(authorId);
        comment.parentId = parentId;
        comment.content = Objects.requireNonNull(content);
        comment.status = CommentStatus.VISIBLE;
        comment.edited = false;
        comment.createdAt = now;
        comment.updatedAt = now;
        return comment;
    }

    public void edit(String content, Instant now) {
        this.content = Objects.requireNonNull(content);
        this.updatedAt = now;
        this.edited = true;
    }

    /** Soft delete: the row stays so reports can still show what was reported. */
    public void remove(UUID actorId, Instant now) {
        if (status == CommentStatus.REMOVED) {
            return;
        }
        status = CommentStatus.REMOVED;
        removedAt = now;
        removedBy = actorId;
        updatedAt = now;
    }

    public boolean isVisible() {
        return status == CommentStatus.VISIBLE;
    }

    public UUID getId() {
        return id;
    }

    public UUID getLessonId() {
        return lessonId;
    }

    public UUID getCourseId() {
        return courseId;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public UUID getParentId() {
        return parentId;
    }

    public String getContent() {
        return content;
    }

    public CommentStatus getStatus() {
        return status;
    }

    public boolean isEdited() {
        return edited;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getRemovedAt() {
        return removedAt;
    }

    public UUID getRemovedBy() {
        return removedBy;
    }
}
