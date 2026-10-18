package com.project.online_platform.learning.dto.request;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Body of POST /api/v1/learning/sync (UC-OFF-06): at most 100 operations. */
public record SyncRequest(@NotNull List<@Valid @NotNull SyncOperation> operations) {
}
