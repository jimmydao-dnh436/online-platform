package com.project.online_platform.assessment.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.assessment.model.AssessmentMode;
import com.project.online_platform.assessment.model.AttemptStatus;

/** One attempt joined with its assessment, as the history query returns it. */
public record AttemptHistoryRow(
        UUID attemptId,
        UUID assessmentId,
        String assessmentTitle,
        UUID courseId,
        AssessmentMode mode,
        AttemptStatus status,
        boolean offlineSync,
        BigDecimal score,
        BigDecimal maxPoints,
        Instant startedAt,
        Instant submittedAt,
        Integer maxAttempts,
        Instant deadlineAt) {
}
