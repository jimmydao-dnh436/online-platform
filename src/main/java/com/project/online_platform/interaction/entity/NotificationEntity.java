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
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import org.springframework.data.domain.Persistable;

/**
 * One in-app notification of a user (FR-INT-07, FR-INT-08).
 * <p>
 * The id is assigned in {@link #create}, not by the database. Spring Data's {@code save()} decides between INSERT
 * and {@code merge()} by asking "is this entity new?", and for an assigned id without a {@code @Version} it
 * guesses "not new" and calls {@code merge()}, which first SELECTs the row. That costs one extra query per
 * notification and stops Hibernate from batching the INSERTs. Implementing {@link Persistable} lets the entity
 * answer the question itself, so {@code saveAll} on new notifications is a plain batched INSERT.
 */
@Entity
@Table(name = "notifications", indexes = {
        @Index(name = "idx_notifications_user_created", columnList = "user_id, created_at"),
        @Index(name = "idx_notifications_user_unread", columnList = "user_id, read_at")
})
public class NotificationEntity implements Persistable<UUID> {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 32)
    private NotificationType type;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "message", length = 1000)
    private String message;

    /** Client-side path the notification opens, if any. */
    @Column(name = "link", length = 500)
    private String link;

    @Column(name = "reference_id")
    private UUID referenceId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "read_at")
    private Instant readAt;

    /** True from {@link #create} until the row is stored or loaded; never persisted. */
    @Transient
    private boolean isNew;

    protected NotificationEntity() {
        // JPA
    }

    public static NotificationEntity create(UUID userId, NotificationType type, String title, String message,
            String link, UUID referenceId, Instant now) {
        NotificationEntity notification = new NotificationEntity();
        notification.id = UUID.randomUUID();
        notification.userId = Objects.requireNonNull(userId);
        notification.type = Objects.requireNonNull(type);
        notification.title = Objects.requireNonNull(title);
        notification.message = message;
        notification.link = link;
        notification.referenceId = referenceId;
        notification.createdAt = now;
        notification.isNew = true;
        return notification;
    }

    public void markRead(Instant now) {
        if (readAt == null) {
            readAt = now;
        }
    }

    public boolean isRead() {
        return readAt != null;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostPersist
    @PostLoad
    void markNotNew() {
        isNew = false;
    }

    public UUID getUserId() {
        return userId;
    }

    public NotificationType getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public String getMessage() {
        return message;
    }

    public String getLink() {
        return link;
    }

    public UUID getReferenceId() {
        return referenceId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getReadAt() {
        return readAt;
    }
}
