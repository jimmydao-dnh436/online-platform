package com.project.online_platform.course.dto.request;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.validation.constraints.*;

public record CreateCourseRequest(
    @NotBlank(message = "Title is required")
    @Size(max = 200)
    String title,

    @Size(max = 10000)
    String description,

    @Size(max = 5000)
    String requirements,

    @Size(max = 500)
    String thumbnailUrl,

    @NotNull(message = "Category is required")
    UUID categoryId,

    @DecimalMin(value = "0.00", message = "Price must not be negative")
    @Digits(integer = 10, fraction = 2, message = "Invalid price format")
    BigDecimal price
) {
}
