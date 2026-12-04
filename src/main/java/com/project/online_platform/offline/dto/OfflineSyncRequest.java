package com.project.online_platform.offline.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

public record OfflineSyncRequest(@NotEmpty @Valid List<SyncItem> items) {

    public record SyncItem(
            @NotNull UUID assessmentId,
            BigDecimal score,
            @NotNull Instant startedAt,
            @NotNull Instant completedAt) {
    }
}