package com.project.online_platform.learning.entity;

import java.io.Serializable;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * Composite primary key of {@code sync_operations}: a receipt is identified by the account that sent the operation
 * and the id the device made for it, so two accounts can use the same {@code operationId} independently.
 * <p>
 * Go equivalent: a struct used as a map key, here {@code struct{ UserID, OperationID uuid.UUID }}. A record gives
 * the {@code equals}/{@code hashCode} that JPA needs for an embedded id.
 */
@Embeddable
public record SyncOperationKey(
        @Column(name = "user_id", nullable = false) UUID userId,
        @Column(name = "operation_id", nullable = false) UUID operationId) implements Serializable {
}
