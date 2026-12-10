package com.project.online_platform.course.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.course.entity.CourseLevel;
import com.project.online_platform.course.entity.CourseStatus;

public record CourseResponse(
        UUID id,
        String title,
        String subtitle,
        String slug,
        String description,
        String requirements,
        String thumbnailUrl,
        CourseLevel level,
        CourseStatus status,
        UUID categoryId,
        String categoryTitle,
        UUID instructorId,
        Instant createdAt,
        Instant updatedAt,
        Instant publishedAt,
        /** Send back as {@code expectedVersion} when editing or changing visibility. */
        long version,
        /** True while an administrator keeps the course hidden. */
        boolean hiddenByAdmin
) {
}
