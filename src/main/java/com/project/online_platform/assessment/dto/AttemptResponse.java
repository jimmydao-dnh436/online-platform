package com.project.online_platform.assessment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.project.online_platform.assessment.model.AssessmentAttemptEntity;
import com.project.online_platform.assessment.model.AttemptStatus;

public record AttemptResponse(
        UUID attemptId,
        UUID assessmentId,
        AttemptStatus status,
        Instant startedAt,
        Instant deadlineAt,
        Instant submittedAt,
        BigDecimal score,
        List<AssessmentResponse.QuestionDto> questions) {

    public static AttemptResponse from(AssessmentAttemptEntity attempt,
                                       List<AssessmentResponse.QuestionDto> questions) {
        return new AttemptResponse(
                attempt.getId(),
                attempt.getAssessmentId(),
                attempt.getStatus(),
                attempt.getStartedAt(),
                attempt.getDeadlineAt(),
                attempt.getSubmittedAt(),
                attempt.getScore(),
                questions);
    }
}