package com.project.online_platform.course.dto.request;

import jakarta.validation.constraints.Size;

public record UpdateSectionRequest(
    @Size(max = 200)
    String title,

    @Size(max = 10000)
    String description
) {
}
