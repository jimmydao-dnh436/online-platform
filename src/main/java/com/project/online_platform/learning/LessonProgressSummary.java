package com.project.online_platform.learning;

import java.time.Instant;
import java.util.UUID;

/**
 * Progress of one lesson for one learner (used by reports).
 *
 * @param status IN_PROGRESS or COMPLETED (a lesson never opened has no entry)
 */
public record LessonProgressSummary(
        UUID lessonId,
        String status,
        Integer furthestPositionSeconds,
        Instant completedAt,
        Instant updatedAt) {
}
