package com.project.online_platform.course.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import com.project.online_platform.course.entity.CourseStatus;

public record CourseResponse(
        UUID id,
        String title,
        String slug,
        String description,
        String requirements,
        String thumbnailUrl,
        BigDecimal price,
        CourseStatus status,
        UUID categoryId,
        String categoryTitle,
        UUID instructorId,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime publishedAt
) {
}
