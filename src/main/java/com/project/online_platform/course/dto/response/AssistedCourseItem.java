package com.project.online_platform.course.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.course.entity.CourseStatus;

/** Row of "Courses you assist". {@code ownerName} is null when the owner's account was deleted. */
public record AssistedCourseItem(
        UUID courseId,
        String title,
        String slug,
        String thumbnailUrl,
        CourseStatus status,
        String categoryName,
        String ownerName,
        boolean canGrade,
        Instant addedAt
) {
}
