package com.project.online_platform.assessment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.assessment.model.AssessmentMode;
import com.project.online_platform.assessment.model.AttemptStatus;

/**
 * One row of the learner's own attempt history. {@code score} is null while the attempt is IN_PROGRESS (as in the result
 * view) and for an offline practice record ({@code offlineSync}), which has no official score.
 */
public record MyAttemptResponse(
        UUID attemptId,
        UUID assessmentId,
        String assessmentTitle,
        UUID courseId,
        String courseTitle,
        AssessmentMode type,
        AttemptStatus status,
        boolean offlineSync,
        BigDecimal score,
        BigDecimal maxPoints,
        Instant startedAt,
        Instant submittedAt,
        Integer maxAttempts,
        Instant deadlineAt) {
}
