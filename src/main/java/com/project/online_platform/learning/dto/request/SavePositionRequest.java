package com.project.online_platform.learning.dto.request;

import java.time.Instant;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * Body of PUT .../lessons/{lessonId}/position (FR-LRN-06). Send {@code positionSeconds} for a video,
 * {@code positionPercent} (0-100) for a document or text. {@code recordedAt} is when the learner was at that
 * position; the server time is used when it is missing or in the future (BR-OFF-04).
 */
public record SavePositionRequest(
        @PositiveOrZero Integer positionSeconds,
        @Min(0) @Max(100) Integer positionPercent,
        Instant recordedAt) {
}
