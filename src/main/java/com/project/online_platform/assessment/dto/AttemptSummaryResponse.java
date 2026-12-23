package com.project.online_platform.assessment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.assessment.model.AssessmentAttemptEntity;
import com.project.online_platform.assessment.model.AttemptStatus;
import com.project.online_platform.user.UserSummary;

public record AttemptSummaryResponse(
        UUID attemptId,
        UUID assessmentId,
        UUID studentId,
        String studentName,
        String studentUsername,
        AttemptStatus status,
        boolean offlineSync,
        BigDecimal score,
        Instant startedAt,
        Instant deadlineAt,
        Instant submittedAt) {

    /** {@code student} is null when the account no longer exists. */
    public static AttemptSummaryResponse from(AssessmentAttemptEntity a, UserSummary student) {
        return new AttemptSummaryResponse(
                a.getId(),
                a.getAssessmentId(),
                a.getStudentId(),
                student == null ? null : student.displayName(),
                student == null ? null : student.username(),
                a.getStatus(),
                a.isOfflineSync(),
                a.getScore(),
                a.getStartedAt(),
                a.getDeadlineAt(),
                a.getSubmittedAt());
    }
}