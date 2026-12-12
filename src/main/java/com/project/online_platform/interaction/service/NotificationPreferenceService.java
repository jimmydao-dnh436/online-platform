package com.project.online_platform.interaction.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.interaction.dto.request.UpdateNotificationPreferencesRequest;
import com.project.online_platform.interaction.dto.response.NotificationPreferencesResponse;
import com.project.online_platform.interaction.entity.NotificationPreferenceEntity;
import com.project.online_platform.interaction.repository.NotificationPreferenceRepository;

/** FR-INT-10 / UC-INT-04: a user reads and changes their own notification switches. */
@Service
public class NotificationPreferenceService {

    private final NotificationPreferenceRepository preferences;

    public NotificationPreferenceService(NotificationPreferenceRepository preferences) {
        this.preferences = preferences;
    }

    /** The saved preferences, or the defaults; reading never creates a row. */
    @Transactional(readOnly = true)
    public NotificationPreferencesResponse get(UUID userId) {
        return NotificationPreferencesResponse.from(
                preferences.findById(userId).orElseGet(() -> NotificationPreferenceEntity.defaultsFor(userId)));
    }

    @Transactional
    public NotificationPreferencesResponse update(UUID userId, UpdateNotificationPreferencesRequest request) {
        preferences.upsert(userId, request.deadlineReminders(), request.courseAnnouncements(), request.emailEnabled());
        return NotificationPreferencesResponse.from(preferences.findById(userId).orElseThrow());
    }
}
