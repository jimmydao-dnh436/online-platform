package com.project.online_platform.assessment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.project.online_platform.assessment.model.AttemptStatus;
import com.project.online_platform.assessment.model.QuestionType;

public record AttemptResultResponse(
        UUID attemptId,
        UUID assessmentId,
        AttemptStatus status,
        boolean gradesPublished,
        BigDecimal totalScore,
        BigDecimal maxPoints,
        Instant submittedAt,
        List<QuestionResultDto> details) {

    public record QuestionResultDto(
            UUID questionId,
            int questionOrder,
            QuestionType questionType,
            String content,
            String studentAnswer,
            String correctAnswer,
            String explanation,
            BigDecimal earnedPoints,
            BigDecimal maxPoints,
            String instructorFeedback) {
    }
}