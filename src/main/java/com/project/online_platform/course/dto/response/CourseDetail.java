package com.project.online_platform.course.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.project.online_platform.course.entity.CourseStatus;

public record CourseDetail(
    Long id, String slug, String title, String thumbnailUrl, String description,
    String categorySlug, String categoryName, BigDecimal price,
    CourseStatus status, LocalDateTime publishedAt, LocalDateTime updatedAt
) 
{}
