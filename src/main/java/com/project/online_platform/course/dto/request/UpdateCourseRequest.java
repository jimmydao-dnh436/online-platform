package com.project.online_platform.course.dto.request;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;

/**
 * FR-CRS-06 Edit course information. A null field means "keep the current value"; an empty string on a
 * nullable text field clears it.
 */
public record UpdateCourseRequest(
    @Size(max = 200)
    String title,

    @Size(max = 10000)
    String description,

    @Size(max = 5000)
    String requirements,

    @Size(max = 500)
    String thumbnailUrl,

    UUID categoryId,

    @DecimalMin(value = "0.00", message = "Price must not be negative")
    @Digits(integer = 10, fraction = 2, message = "Invalid price format")
    BigDecimal price
) {
}
