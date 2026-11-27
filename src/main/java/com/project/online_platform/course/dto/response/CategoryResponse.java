package com.project.online_platform.course.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.course.entity.CategoryStatus;

/** Category option for the public catalogue filter. */
public record CategoryResponse(
    UUID id, String title, String description, CategoryStatus status, String slug, Instant createdAt, UUID createdBy
) {
}
