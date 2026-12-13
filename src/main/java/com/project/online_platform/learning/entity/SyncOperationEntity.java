package com.project.online_platform.learning.entity;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Persistable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/**
 * Table {@code sync_operations}: the receipt of every offline operation already processed, so that sending it again
 * has the effect of sending it once (FR-OFF-12, NFR-PWA-05).
 * <p>
 * A receipt is identified by (account, operation id) and records a digest of the payload that was sent, so a replay
 * can be told apart from a different request that reuses the id. {@code payloadDigest} is {@code null} for receipts
 * written before the digest existed: their payload was never stored and cannot be verified.
 */
@Entity
@Table(name = "sync_operations", indexes = @Index(name = "idx_sync_operations_user", columnList = "user_id, processed_at"))
public class SyncOperationEntity implements Persistable<SyncOperationKey> {

    @EmbeddedId
    private SyncOperationKey id;

    @Column(name = "type", nullable = false, length = 32)
    private String type;

    @Column(name = "result", nullable = false, length = 16)
    private String result;

    @Column(name = "code", length = 64)
    private String code;

    /** Lowercase hex SHA-256 of the validated operation, or {@code null} for a legacy receipt. */
    @Column(name = "payload_digest", length = 64)
    private String payloadDigest;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt;

    protected SyncOperationEntity() {
        // JPA
    }

    public SyncOperationEntity(UUID userId, UUID operationId, String type, String result, String code,
            String payloadDigest, Instant processedAt) {
        this.id = new SyncOperationKey(userId, operationId);
        this.type = type;
        this.result = result;
        this.code = code;
        this.payloadDigest = payloadDigest;
        this.processedAt = processedAt;
    }

    /** The id comes from the device: always INSERT, so a receipt that already exists fails on the primary key. */
    @Override
    public boolean isNew() {
        return true;
    }

    @Override
    public SyncOperationKey getId() {
        return id;
    }

    public UUID getUserId() {
        return id.userId();
    }

    public UUID getOperationId() {
        return id.operationId();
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

    public String getPayloadDigest() {
        return payloadDigest;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
