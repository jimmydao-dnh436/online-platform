package com.project.online_platform.assessment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.project.online_platform.assessment.model.AssessmentEntity;
import com.project.online_platform.assessment.model.AssessmentMode;
import com.project.online_platform.assessment.model.AssessmentQuestionEntity;
import com.project.online_platform.assessment.model.AssessmentStatus;
import com.project.online_platform.assessment.model.QuestionType;

public record AssessmentResponse(
        UUID id,
        UUID courseId,
        UUID lessonId,
        String title,
        String description,
        AssessmentMode mode,
        AssessmentStatus status,
        Integer timeLimitMinutes,
        Integer maxAttempts,
        BigDecimal totalPoints,
        boolean gradesPublished,
        Instant createdAt,
        List<QuestionDto> questions) {

    public record QuestionDto(
            UUID id,
            int questionOrder,
            QuestionType questionType,
            String content,
            String optionsJson,
            String correctAnswer,
            String explanation,
            BigDecimal points) {

        /** Dùng cho Giảng viên hoặc gói PRACTICE offline (bao gồm đáp án & giải thích). */
        public static QuestionDto withAnswer(AssessmentQuestionEntity q) {
            return new QuestionDto(q.getId(), q.getQuestionOrder(), q.getQuestionType(),
                    q.getContent(), q.getOptionsJson(), q.getCorrectAnswer(), q.getExplanation(), q.getPoints());
        }

        /** Dùng cho Học viên đang làm bài GRADED (ẩn tuyệt đối đáp án & giải thích). */
        public static QuestionDto withoutAnswer(AssessmentQuestionEntity q) {
            return new QuestionDto(q.getId(), q.getQuestionOrder(), q.getQuestionType(),
                    q.getContent(), q.getOptionsJson(), null, null, q.getPoints());
        }
    }

    public static AssessmentResponse from(AssessmentEntity a, List<QuestionDto> questions) {
        return new AssessmentResponse(
                a.getId(), a.getCourseId(), a.getLessonId(), a.getTitle(), a.getDescription(),
                a.getMode(), a.getStatus(), a.getTimeLimitMinutes(), a.getMaxAttempts(),
                a.getTotalPoints(), a.isGradesPublished(), a.getCreatedAt(), questions);
    }
}