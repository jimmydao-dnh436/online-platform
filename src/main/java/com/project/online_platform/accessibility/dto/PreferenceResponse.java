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

    public static final int DEFAULT_FONT_SCALE = 100;
    public static final ThemeMode DEFAULT_THEME = ThemeMode.LIGHT;
    public static final boolean DEFAULT_HIGH_CONTRAST = false;

    public static PreferenceResponse defaults() {
        return new PreferenceResponse(
                DEFAULT_FONT_SCALE,
                DEFAULT_THEME,
                DEFAULT_HIGH_CONTRAST,
                0,
                null);
    }

    public static PreferenceResponse from(UserPreferenceEntity entity) {
        return new PreferenceResponse(
                entity.getFontScale(),
                entity.getTheme(),
                entity.isHighContrast(),
                entity.getRevision(),
                entity.getUpdatedAt());
    }
}