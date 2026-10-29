package com.project.online_platform.interaction.dto.response;

import com.project.online_platform.interaction.entity.NotificationPreferenceEntity;

public record NotificationPreferenceResponse(
        boolean inApp,
        boolean email,
        boolean deadlineReminders,
        boolean courseAnnouncements) {

    public static NotificationPreferenceResponse from(NotificationPreferenceEntity preferences) {
        return new NotificationPreferenceResponse(preferences.isInAppEnabled(), preferences.isEmailEnabled(),
                preferences.isDeadlineRemindersEnabled(), preferences.isCourseAnnouncementsEnabled());
    }
}
