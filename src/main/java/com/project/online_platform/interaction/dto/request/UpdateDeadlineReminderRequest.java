package com.project.online_platform.interaction.dto.request;

import java.time.Instant;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Partial update of a reminder that was not sent yet: an absent field keeps its value. */
public record UpdateDeadlineReminderRequest(
        @Size(max = 200) @Pattern(regexp = ".*\\S.*", message = "must not be blank") String title,
        Instant dueAt) {
}
