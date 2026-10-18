package com.project.online_platform.learning.dto.response;

import java.util.UUID;

import com.project.online_platform.learning.EnrolmentStatus;

/** Course progress (FR-LRN-09, FR-LRN-10). */
public record ProgressResponse(
        UUID courseId,
        int percent,
        int completedLessons,
        int totalLessons,
        EnrolmentStatus status) {
}
