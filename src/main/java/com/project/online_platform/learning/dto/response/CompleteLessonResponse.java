package com.project.online_platform.learning.dto.response;

import java.time.Instant;
import java.util.UUID;

/** Result of completing a lesson (FR-LRN-08 to FR-LRN-10). {@code nextLessonId} is null after the last lesson. */
public record CompleteLessonResponse(
        UUID lessonId,
        Instant completedAt,
        ProgressResponse courseProgress,
        UUID nextLessonId) {
}
