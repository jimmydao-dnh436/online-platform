package com.project.online_platform.course.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.project.online_platform.course.entity.ContentType;
import com.project.online_platform.course.entity.CourseLevel;
import com.project.online_platform.course.entity.CourseStatus;

/**
 * Public course detail (FR-CRS-04). Lesson material URLs are intentionally not exposed. {@code instructorName} is
 * null when the owner's account was deleted.
 */
public record CourseDetail(
    UUID id,
    String slug,
    String title,
    String subTitle,
    String thumbnailUrl,
    String description,
    String requirements,
    String categorySlug,
    String categoryName,
    CourseLevel level,
    CourseStatus status,
    UUID instructorId,
    String instructorName,
    Instant publishedAt,
    Instant updatedAt,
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
