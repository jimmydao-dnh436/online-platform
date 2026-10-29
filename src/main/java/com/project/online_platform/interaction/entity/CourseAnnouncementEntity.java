package com.project.online_platform.interaction.entity;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** An announcement published by the course team (FR-INT-11). */
@Entity
@Table(name = "course_announcements", indexes = {
        @Index(name = "idx_course_announcements_course_created", columnList = "course_id, created_at")
})
public class CourseAnnouncementEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "course_id", nullable = false)
    private UUID courseId;

    @Column(name = "author_id", nullable = false)
    private UUID authorId;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected CourseAnnouncementEntity() {
        // JPA
    }

    public static CourseAnnouncementEntity publish(UUID courseId, UUID authorId, String title, String content,
            Instant now) {
        CourseAnnouncementEntity announcement = new CourseAnnouncementEntity();
        announcement.id = UUID.randomUUID();
        announcement.courseId = Objects.requireNonNull(courseId);
        announcement.authorId = Objects.requireNonNull(authorId);
        announcement.title = Objects.requireNonNull(title);
        announcement.content = Objects.requireNonNull(content);
        announcement.createdAt = now;
        return announcement;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCourseId() {
        return courseId;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public String getTitle() {
        return title;
    }

    public String getContent() {
        return content;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
