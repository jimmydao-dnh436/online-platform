package com.project.online_platform.course.dto.request;

import com.project.online_platform.course.entity.CategoryStatus;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateCategoryRequest(
    @NotBlank(message = "Title is required") @Size(max = 200) String title,
    @Size(max = 10000) String description,
    @NotNull(message = "Status is required") CategoryStatus status
)
{}
