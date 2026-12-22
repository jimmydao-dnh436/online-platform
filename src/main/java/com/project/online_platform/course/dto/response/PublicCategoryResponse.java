package com.project.online_platform.course.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.course.entity.CategoryStatus;

/** Category option of the public catalogue filter. Unlike {@link CategoryResponse} it does not name who created it. */
public record PublicCategoryResponse(
        UUID id, String title, String description, CategoryStatus status, String slug, Instant createdAt) {
}
