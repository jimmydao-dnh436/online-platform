package com.project.online_platform.assessment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PracticePackageView(
        UUID id,
        UUID courseId,
        UUID lessonId,
        String title,
        String description,
        String mode,
        String status,
        Integer timeLimitMinutes,
        Integer maxAttempts,
        BigDecimal totalPoints,
        boolean gradesPublished,
        long version,
        Instant createdAt,
        Instant updatedAt,
        List<QuestionView> questions) {

    public record QuestionView(
            UUID id,
            int questionOrder,
            String questionType,
            String content,
            String optionsJson,
            String correctAnswer,
            String explanation,
            BigDecimal points) {
    }
}