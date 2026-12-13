package com.project.online_platform.course.dto.request;

import com.project.online_platform.course.entity.CourseStatus;

import jakarta.validation.constraints.NotNull;

/**
 * FR-CRS-11 Change course visibility. Only PUBLISHED and HIDDEN are accepted by the instructor flow.
 * {@code expectedVersion} is the {@code version} the caller last read.
 */
public record ChangeCourseVisibilityRequest(
    @NotNull(message = "Visibility is required")
    CourseStatus visibility,

    @NotNull(message = "expectedVersion is required")
    Long expectedVersion
) {
}
