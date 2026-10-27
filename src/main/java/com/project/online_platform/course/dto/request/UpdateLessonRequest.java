package com.project.online_platform.course.dto.request;

import com.project.online_platform.course.entity.ContentType;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record UpdateLessonRequest(
    @Size(max = 200)
    String title,

    @Size(max = 10000)
    String description,

    ContentType contentType,

    @Size(max = 500)
    String contentUrl,

    @Size(max = 100000)
    String content,

    @Min(value = 1, message = "Duration must be positive")
    Integer durationSeconds
) {
}
