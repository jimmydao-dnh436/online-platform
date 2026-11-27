package com.project.online_platform.course.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.course.entity.CourseLevel;
import com.project.online_platform.course.entity.CourseStatus;

/** Row of the instructor course list (FR-CRS-12). */
public record InstructorCourseItem(
        UUID id,
        String title,
        String slug,
        String thumbnailUrl,
        CourseLevel level,
        CourseStatus status,
        String categoryName,
        Instant createdAt,
        Instant updatedAt,
        Instant publishedAt
) {
}
