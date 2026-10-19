package com.project.online_platform.course.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.project.online_platform.course.entity.CourseStatus;
public record CourseResponse(
        Long id,
        String title,
        String slug,
        String description,
        String requirements,
        String thumbnailUrl,
        BigDecimal price,
        CourseStatus status,
        Long categoryId,
        String categoryTitle,
        Long instructorId,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}