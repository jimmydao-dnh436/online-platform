package com.project.online_platform.offline.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record OfflineSyncRequest(
        @NotEmpty @Size(max = 100, message = "Maximum 100 offline items per sync request")
        List<@NotNull @Valid SyncItem> items) {

    public record SyncItem(
            UUID localAttemptId,
            @NotNull UUID assessmentId,
            BigDecimal score,
            @NotNull Instant startedAt,
            @NotNull Instant completedAt) {
    }
}