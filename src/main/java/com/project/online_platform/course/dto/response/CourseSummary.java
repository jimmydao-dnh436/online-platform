package com.project.online_platform.course.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record CourseSummary(
    UUID id, String slug, String title, String thumbnailUrl,
    String categoryName, BigDecimal price
) {
}
