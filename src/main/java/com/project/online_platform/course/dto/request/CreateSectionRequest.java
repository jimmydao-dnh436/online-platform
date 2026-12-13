package com.project.online_platform.course.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateSectionRequest(
    @NotBlank(message = "Title is required")
    @Size(max = 200)
    String title,

    @Size(max = 10000)
    String description
) {
}
