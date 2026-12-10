package com.project.online_platform.accessibility.dto;

import com.project.online_platform.accessibility.model.ThemeMode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdatePreferenceRequest(
        @NotNull(message = "fontScale is required")
        @Min(value = 80, message = "fontScale must be at least 80")
        @Max(value = 150, message = "fontScale must be at most 150")
        Integer fontScale,

        @NotNull(message = "theme is required")
        ThemeMode theme,

        @NotNull(message = "highContrast is required")
        Boolean highContrast
) {}