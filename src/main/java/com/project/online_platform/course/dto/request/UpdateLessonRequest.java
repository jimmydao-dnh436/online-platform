package com.project.online_platform.course.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record UpdateLessonRequest(
    @Size(max = 200)
    String title,

    @Size(max = 10000)
    String description,

    @Min(value = 1, message = "Duration must be positive")
    Integer durationSeconds
) {
}
