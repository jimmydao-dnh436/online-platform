package com.project.online_platform.learning.dto.request;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;

/**
 * One operation from the offline queue (UC-OFF-04). {@code operationId} is created on the device.
 * Only {@code operationId} is validated for the whole request: any other invalid field makes this one operation
 * REJECTED with VALIDATION_ERROR and leaves the others alone (see OfflineSyncService), so they are plain
 * nullable fields here and {@code type} is read as text.
 */
public record SyncOperation(
        @NotNull UUID operationId,
        String type,
        UUID courseId,
        UUID lessonId,
        Integer positionSeconds,
        Integer positionPercent,
        Instant recordedAt) {
}
