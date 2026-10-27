package com.project.online_platform.learning.dto.request;

import java.time.Instant;

/** Optional body of POST .../lessons/{lessonId}/complete (FR-LRN-08). */
public record CompleteLessonRequest(Instant recordedAt) {
}
