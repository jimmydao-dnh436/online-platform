package com.project.online_platform.learning.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.learning.EnrolmentStatus;

/** One card of My Courses (FR-LRN-03). */
public record MyCourseItem(
        UUID enrolmentId,
        UUID courseId,
        String courseTitle,
        String thumbnailUrl,
        String ownerName,
        EnrolmentStatus status,
        int progressPercent,
        UUID lastLessonId,
        String lastLessonTitle,
        Instant lastAccessedAt) {
}
