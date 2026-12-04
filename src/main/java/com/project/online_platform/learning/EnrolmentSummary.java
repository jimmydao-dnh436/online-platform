package com.project.online_platform.learning;

import java.time.Instant;
import java.util.UUID;

/** Read-only view of an enrolment for other modules. */
public record EnrolmentSummary(
        UUID enrolmentId,
        UUID userId,
        UUID courseId,
        EnrolmentStatus status,
        int progressPercent,
        int completedLessons,
        int totalLessons,
        Instant enrolledAt,
        Instant lastAccessedAt,
        Instant completedAt) {
}
