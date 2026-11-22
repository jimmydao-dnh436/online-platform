package com.project.online_platform.course.dto.response;

import java.util.UUID;

import com.project.online_platform.course.entity.CourseLevel;

public record CourseSummary(
    UUID id, String slug, String title, String thumbnailUrl,
    String categoryName, CourseLevel level
) {
}
