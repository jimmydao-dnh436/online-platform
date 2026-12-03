package com.project.online_platform.offline.dto;

import java.util.List;
import java.util.UUID;

public record OfflineSyncResponse(
        int syncedCount,
        List<UUID> syncedAttemptIds) {
}