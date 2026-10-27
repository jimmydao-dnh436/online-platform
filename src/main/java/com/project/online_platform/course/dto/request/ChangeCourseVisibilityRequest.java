package com.project.online_platform.course.dto.request;

import com.project.online_platform.course.entity.CourseStatus;

import jakarta.validation.constraints.NotNull;

/** FR-CRS-11 Change course visibility. Only PUBLISHED and HIDDEN are accepted by the instructor flow. */
public record ChangeCourseVisibilityRequest(
    @NotNull(message = "Visibility is required")
    CourseStatus visibility
) {
}
