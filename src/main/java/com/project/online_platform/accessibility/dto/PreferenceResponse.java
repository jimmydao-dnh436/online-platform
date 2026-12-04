package com.project.online_platform.accessibility.dto;

import java.time.Instant;

import com.project.online_platform.accessibility.model.ThemeMode;
import com.project.online_platform.accessibility.model.UserPreferenceEntity;

public record PreferenceResponse(
        int fontScale,
        ThemeMode theme,
        boolean highContrast,
        int revision,
        Instant updatedAt) {

    public static PreferenceResponse from(UserPreferenceEntity entity) {
        return new PreferenceResponse(
                entity.getFontScale(),
                entity.getTheme(),
                entity.isHighContrast(),
                entity.getRevision(),
                entity.getUpdatedAt());
    }
}