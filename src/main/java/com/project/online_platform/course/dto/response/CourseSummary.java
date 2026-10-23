package com.project.online_platform.course.dto.response;

import java.math.BigDecimal;

public record CourseSummary(
    Long id, String slug, String title, String thumbnailUrl,
    String categoryName, BigDecimal price
)
{}