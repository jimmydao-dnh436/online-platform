package com.project.online_platform.admin.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.project.online_platform.admin.entity.AuditEntryEntity;

public record AuditEntryResponse(
        UUID id,
        Instant occurredAt,
        UUID actorId,
        String action,
        String targetType,
        String targetId,
        String reason,
        Map<String, String> details) {

    public static AuditEntryResponse from(AuditEntryEntity e) {
        return new AuditEntryResponse(e.getId(), e.getOccurredAt(), e.getActorId(), e.getAction(), e.getTargetType(),
                e.getTargetId(), e.getReason(), e.getDetails());
    }
}
