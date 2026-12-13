package com.project.online_platform.interaction.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.interaction.entity.NotificationEntity;

public record NotificationResponse(
        UUID id,
        String type,
        String title,
        String message,
        String link,
        UUID referenceId,
        Instant createdAt,
        Instant readAt) {

    public static NotificationResponse from(NotificationEntity notification) {
        return new NotificationResponse(notification.getId(), notification.getType().name(),
                notification.getTitle(), notification.getMessage(), notification.getLink(),
                notification.getReferenceId(), notification.getCreatedAt(), notification.getReadAt());
    }
}
