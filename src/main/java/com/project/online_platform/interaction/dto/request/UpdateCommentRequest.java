package com.project.online_platform.interaction.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** FR-INT-04: edit an own comment. */
public record UpdateCommentRequest(@NotBlank @Size(max = 5000) String content) {
}
