package com.project.online_platform.interaction.dto.request;

/**
 * FR-INT-10: change notification preferences. A null (or absent) field keeps the current value. In-app notifications
 * cannot be switched off as a whole, so there is no {@code inApp} field.
 */
public record UpdateNotificationPreferencesRequest(
        Boolean deadlineReminders,
        Boolean courseAnnouncements,
        Boolean emailEnabled) {
}
