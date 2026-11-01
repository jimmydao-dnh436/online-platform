package com.project.online_platform.admin.entity;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;

/**
 * Table {@code audit_entries} (FR-ADM-09, BR-ADM-01): who did what to which object, when and why.
 * Entries are never changed or deleted by the application (NFR-ADM-01). No setters on purpose.
 */
@Entity
@Table(name = "audit_entries", indexes = {
        @Index(name = "idx_audit_entries_occurred_at", columnList = "occurred_at"),
        @Index(name = "idx_audit_entries_action", columnList = "action, occurred_at"),
        @Index(name = "idx_audit_entries_target", columnList = "target_id, occurred_at")
})
public class AuditEntryEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "actor_id", nullable = false)
    private UUID actorId;

    @Column(name = "action", nullable = false, length = 32)
    private String action;

    @Column(name = "target_type", nullable = false, length = 16)
    private String targetType;

    @Column(name = "target_id", nullable = false)
    private UUID targetId;

    @Column(name = "reason", length = 500)
    private String reason;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "audit_entry_details", joinColumns = @JoinColumn(name = "audit_entry_id"))
    @MapKeyColumn(name = "detail_key", length = 32)
    @Column(name = "detail_value", length = 500)
    private Map<String, String> details = new LinkedHashMap<>();

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    protected AuditEntryEntity() {
        // JPA
    }

    public AuditEntryEntity(UUID actorId, String action, String targetType, UUID targetId, String reason,
            Map<String, String> details, Instant occurredAt) {
        this.id = UUID.randomUUID();
        this.actorId = actorId;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.reason = reason;
        this.details = details == null ? new LinkedHashMap<>() : new LinkedHashMap<>(details);
        this.occurredAt = occurredAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getActorId() {
        return actorId;
    }

    public String getAction() {
        return action;
    }

    public String getTargetType() {
        return targetType;
    }

    public UUID getTargetId() {
        return targetId;
    }

    public String getReason() {
        return reason;
    }

    public Map<String, String> getDetails() {
        return Map.copyOf(details);
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
