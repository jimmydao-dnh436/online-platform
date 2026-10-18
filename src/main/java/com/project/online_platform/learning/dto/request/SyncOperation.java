package com.project.online_platform.learning.dto.request;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/** One operation from the offline queue (UC-OFF-04). {@code operationId} is created on the device. */
public record SyncOperation(
        @NotNull UUID operationId,
        @NotNull SyncOperationType type,
        @NotNull UUID courseId,
        @NotNull UUID lessonId,
        @PositiveOrZero Integer positionSeconds,
        @Min(0) @Max(100) Integer positionPercent,
        @NotNull Instant recordedAt) {
}
