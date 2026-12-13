package com.project.online_platform.interaction.dto.request;

import java.time.Instant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** FR-INT-09: the course team sets a deadline that learners are reminded about. */
public record CreateDeadlineReminderRequest(
        @NotBlank @Size(max = 200) String title,
        @NotNull Instant dueAt) {
}
