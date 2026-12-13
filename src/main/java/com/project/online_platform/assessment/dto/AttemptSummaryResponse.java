package com.project.online_platform.assessment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.assessment.model.AssessmentAttemptEntity;
import com.project.online_platform.assessment.model.AttemptStatus;

public record AttemptSummaryResponse(
        UUID attemptId,
        UUID assessmentId,
        UUID studentId,
        AttemptStatus status,
        boolean offlineSync,
        BigDecimal score,
        Instant startedAt,
        Instant deadlineAt,
        Instant submittedAt) {

    public static AttemptSummaryResponse from(AssessmentAttemptEntity a) {
        return new AttemptSummaryResponse(
                a.getId(),
                a.getAssessmentId(),
                a.getStudentId(),
                a.getStatus(),
                a.isOfflineSync(),
                a.getScore(),
                a.getStartedAt(),
                a.getDeadlineAt(),
                a.getSubmittedAt());
    }
}