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
        Boolean highContrast,

        /**
         * Optional optimistic-concurrency token: the {@code revision} the client last read (0 when nothing is stored
         * yet). When present and different from the stored revision the write is refused with 409. When absent the
         * write overwrites, as before, so clients that predate this field keep working.
         */
        @Min(value = 0, message = "expectedRevision must not be negative")
        Integer expectedRevision
) {

    /** The three display fields without a revision check; keeps callers that do not care about conflicts short. */
    public UpdatePreferenceRequest(Integer fontScale, ThemeMode theme, Boolean highContrast) {
        this(fontScale, theme, highContrast, null);
    }
}