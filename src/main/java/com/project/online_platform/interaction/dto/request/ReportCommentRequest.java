package com.project.online_platform.interaction.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** FR-INT-06: report an inappropriate comment. */
public record ReportCommentRequest(@NotBlank @Size(max = 1000) String reason) {
}
