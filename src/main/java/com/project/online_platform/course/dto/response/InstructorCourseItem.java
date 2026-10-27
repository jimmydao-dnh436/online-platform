package com.project.online_platform.course.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import com.project.online_platform.course.entity.CourseStatus;

/** Row of the instructor course list (FR-CRS-12). */
public record InstructorCourseItem(
        UUID id,
        String title,
        String slug,
        String thumbnailUrl,
        BigDecimal price,
        CourseStatus status,
        String categoryName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime publishedAt
) {
}
