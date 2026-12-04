package com.project.online_platform.accessibility.dto;

import com.project.online_platform.accessibility.model.ThemeMode;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdatePreferenceRequest(
        @Min(80) @Max(150) int fontScale,
        @NotNull ThemeMode theme,
        boolean highContrast) {
}