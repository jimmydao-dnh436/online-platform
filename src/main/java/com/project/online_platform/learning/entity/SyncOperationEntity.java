package com.project.online_platform.learning.entity;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Persistable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/**
 * Table {@code sync_operations}: every offline operation already processed, so that sending it again has
 * the effect of sending it once (FR-OFF-12, NFR-PWA-05).
 */
@Entity
@Table(name = "sync_operations", indexes = @Index(name = "idx_sync_operations_user", columnList = "user_id, processed_at"))
public class SyncOperationEntity implements Persistable<UUID> {

    @Id
    @Column(name = "operation_id", nullable = false)
    private UUID operationId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "type", nullable = false, length = 32)
    private String type;

    @Column(name = "result", nullable = false, length = 16)
    private String result;

    @Column(name = "code", length = 64)
    private String code;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt;

    protected SyncOperationEntity() {
        // JPA
    }

    public SyncOperationEntity(UUID operationId, UUID userId, String type, String result, String code,
            Instant processedAt) {
        this.operationId = operationId;
        this.userId = userId;
        this.type = type;
        this.result = result;
        this.code = code;
        this.processedAt = processedAt;
    }

    /** The id comes from the device: always INSERT, so a duplicate id fails on the primary key. */
    @Override
    public boolean isNew() {
        return true;
    }

    @Override
    public UUID getId() {
        return operationId;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getType() {
        return type;
    }

    public String getResult() {
        return result;
    }

    public String getCode() {
        return code;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
