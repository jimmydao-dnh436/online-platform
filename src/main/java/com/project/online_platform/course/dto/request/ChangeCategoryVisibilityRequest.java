package com.project.online_platform.course.dto.request;

import com.project.online_platform.course.entity.CategoryStatus;

import jakarta.validation.constraints.NotNull;

public record ChangeCategoryVisibilityRequest(
    @NotNull(message = "Visibility is required")
    CategoryStatus visibility
)
{}
