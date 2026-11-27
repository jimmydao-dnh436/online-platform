package com.project.online_platform.course.dto.request;

import java.util.UUID;

import com.project.online_platform.course.entity.CourseLevel;

import jakarta.validation.constraints.Size;

/**
 * FR-CRS-06 Edit course information. A null field means "keep the current value"; an empty string on a
 * nullable text field clears it.
 */
public record UpdateCourseRequest(
    @Size(max = 200)
    String title,

    @Size(max = 200)
    String subtitle,

    @Size(max = 10000)
    String description,

    CourseLevel level,

    @Size(max = 5000)
    String requirements,

    @Size(max = 500)
    String thumbnailUrl,

    UUID categoryId
) {
}
