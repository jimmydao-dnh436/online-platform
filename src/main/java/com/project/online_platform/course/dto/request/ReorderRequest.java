package com.project.online_platform.course.dto.request;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/** New order of chapters or lessons (FR-CRS-07). Every id of the parent must appear exactly once. */
public record ReorderRequest(
    @NotEmpty(message = "The order must contain at least one id")
    List<@NotNull UUID> ids
) {
}
