package com.project.online_platform.learning.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.learning.EnrolmentStatus;

/** One learner of a course as seen by the course team (FR-LRN-12). */
public record LearnerProgressItem(
        UUID userId,
        EnrolmentStatus status,
        int progressPercent,
        int completedLessons,
        int totalLessons,
        Instant enrolledAt,
        Instant lastAccessedAt,
        Instant completedAt) {
}
