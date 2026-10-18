package com.project.online_platform.learning.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.learning.service.LessonState;

/**
 * Stored progress of one lesson after a write.
 *
 * @param applied {@code false} when the position sent was older than the stored one and was ignored
 */
public record LessonProgressResponse(
        UUID lessonId,
        LessonState state,
        Integer positionSeconds,
        Integer positionPercent,
        Instant completedAt,
        boolean applied,
        ProgressResponse courseProgress) {
}
