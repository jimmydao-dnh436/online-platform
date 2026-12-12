package com.project.online_platform.interaction.dto.response;

import java.time.Instant;

import com.project.online_platform.interaction.entity.NotificationPreferenceEntity;

/** The complete preference object; {@code updatedAt} is null for a user who never changed anything. */
public record NotificationPreferencesResponse(
        boolean deadlineReminders,
        boolean courseAnnouncements,
        boolean emailEnabled,
        Instant updatedAt) {

    public static NotificationPreferencesResponse from(NotificationPreferenceEntity entity) {
        return new NotificationPreferencesResponse(entity.isDeadlineReminders(), entity.isCourseAnnouncements(),
                entity.isEmailEnabled(), entity.getUpdatedAt());
    }
}
