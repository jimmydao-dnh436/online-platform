package com.project.online_platform.assessment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.project.online_platform.assessment.model.AttemptStatus;
import com.project.online_platform.assessment.model.QuestionType;

/**
 * @param studentId       set only in the grading views, like {@code studentName}, {@code studentUsername} and
 *                        {@code version}; null in the learner's own views
 * @param version         the value a grader sends back as {@code expectedVersion}
 */
public record AttemptResultResponse(
        UUID attemptId,
        UUID assessmentId,
        String assessmentTitle,
        UUID courseId,
        AttemptStatus status,
        BigDecimal totalScore,
        BigDecimal maxPoints,
        Instant submittedAt,
        List<QuestionResultDto> details,
        UUID studentId,
        String studentName,
        String studentUsername,
        Long version) {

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