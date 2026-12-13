package com.project.online_platform.offline.dto;

import java.util.List;
import java.util.UUID;

public record OfflineSyncResponse(
        int syncedCount,
        List<UUID> syncedAttemptIds,
        List<ItemResult> results) {

    public enum ItemStatus {
        APPLIED,
        DUPLICATE,
        REJECTED
    }

    public record ItemResult(
            UUID localAttemptId,
            UUID assessmentId,
            ItemStatus status,
            UUID attemptId,
            String code,
            String detail) {
    }
}