package com.project.online_platform.course.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record UpdateLessonRequest(
    @Size(max = 200)
    String title,

    @Size(max = 10000)
    String description,

    /** Null/missing keeps the stored URL; a blank string clears it (allowed only if the lesson type needs none). */
    @Size(max = 500)
    String contentUrl,

    /** Null/missing keeps the stored text; a blank string clears it (allowed only if the lesson type needs none). */
    @Size(max = 100000)
    String content,

    @Min(value = 1, message = "Duration must be positive")
    Integer durationSeconds
) {
}
