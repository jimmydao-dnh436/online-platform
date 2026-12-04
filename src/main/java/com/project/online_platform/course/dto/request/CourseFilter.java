package com.project.online_platform.course.dto.request;

import java.util.UUID;

import com.project.online_platform.course.entity.CourseLevel;

/**
 * Filters of the public catalogue (FR-CRS-02, FR-CRS-03).
 *
 * @param keyword    part of the title or description, case-insensitive
 * @param categoryId category id; null means every category
 * @param level      BEGINNER, INTERMEDIATE or ADVANCED; null means every level
 */
public record CourseFilter(String keyword, UUID categoryId, CourseLevel level) {
}
