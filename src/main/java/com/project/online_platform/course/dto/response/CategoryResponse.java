package com.project.online_platform.course.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.course.entity.CategoryStatus;

/** A category as an administrator sees it. */
public record CategoryResponse(
    UUID id, String title, String description, CategoryStatus status, String slug, Instant createdAt, UUID createdBy
) {
}
