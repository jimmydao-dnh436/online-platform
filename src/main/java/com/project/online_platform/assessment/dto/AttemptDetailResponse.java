package com.project.online_platform.assessment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.project.online_platform.assessment.model.AttemptStatus;
import com.project.online_platform.assessment.model.QuestionType;

public record AttemptDetailResponse(
        UUID attemptId,
        UUID assessmentId,
        String assessmentTitle,
        UUID courseId,
        AttemptStatus status,
        Instant startedAt,
        Instant deadlineAt,
        Instant submittedAt,
        int draftRevision,
        List<QuestionWithSavedAnswerDto> questions) {

    public record QuestionWithSavedAnswerDto(
            UUID id,
            int questionOrder,
            QuestionType questionType,
            String content,
            String optionsJson,
            BigDecimal points,
            String savedAnswer) {
    }
}