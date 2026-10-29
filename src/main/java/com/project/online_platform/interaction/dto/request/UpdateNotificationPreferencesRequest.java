package com.project.online_platform.interaction.dto.request;

/**
 * FR-INT-10: change notification preferences. A null field keeps the current value.
 */
public record UpdateNotificationPreferencesRequest(
        Boolean inApp,
        Boolean email,
        Boolean deadlineReminders,
        Boolean courseAnnouncements) {
}
