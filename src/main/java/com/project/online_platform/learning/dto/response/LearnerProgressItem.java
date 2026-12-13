package com.project.online_platform.learning.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.learning.EnrolmentStatus;

/**
 * One learner of a course as seen by the course team (FR-LRN-12).
 *
 * @param learnerName display name from the Account module; {@code null} when that module has no such user
 */
public record LearnerProgressItem(
        UUID userId,
        String learnerName,
        EnrolmentStatus status,
        int progressPercent,
        int completedLessons,
        int totalLessons,
        Instant enrolledAt,
        Instant lastAccessedAt,
        Instant completedAt) {
}
