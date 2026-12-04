package com.project.online_platform.course.dto.request;

import java.util.UUID;

import com.project.online_platform.course.entity.CourseLevel;

import jakarta.validation.constraints.*;

public record CreateCourseRequest(
    @NotBlank(message = "Title is required")
    @Size(max = 200)
    String title,

    @Size(max = 200)
    String subtitle,

    @Size(max = 10000)
    String description,
    
    @NotNull(message = "Level is required")
    CourseLevel level,

    @Size(max = 5000)
    String requirements,

    @Size(max = 500)
    String thumbnailUrl,

    @NotNull(message = "Category is required")
    UUID categoryId
) {
}
