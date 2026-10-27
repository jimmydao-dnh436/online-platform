package com.project.online_platform.course.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import com.project.online_platform.course.entity.ContentType;
import com.project.online_platform.course.entity.CourseStatus;

/** Public course detail (FR-CRS-04). Lesson material URLs are intentionally not exposed. */
public record CourseDetail(
    UUID id,
    String slug,
    String title,
    String thumbnailUrl,
    String description,
    String requirements,
    String categorySlug,
    String categoryName,
    BigDecimal price,
    CourseStatus status,
    UUID instructorId,
    LocalDateTime publishedAt,
    LocalDateTime updatedAt,
    List<PublicSection> sections
) {
    public record PublicSection(
        UUID id,
        String title,
        String description,
        int position,
        List<PublicLesson> lessons
    ) {
    }

    public record PublicLesson(
        UUID id,
        String title,
        String description,
        ContentType contentType,
        Integer durationSeconds,
        int position
    ) {
    }
}
