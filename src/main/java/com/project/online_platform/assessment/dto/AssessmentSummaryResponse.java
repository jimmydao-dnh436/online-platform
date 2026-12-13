package com.project.online_platform.assessment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.assessment.model.AssessmentEntity;
import com.project.online_platform.assessment.model.AssessmentMode;
import com.project.online_platform.assessment.model.AssessmentStatus;

public record AssessmentSummaryResponse(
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
        Instant createdAt) {

    public static AssessmentSummaryResponse from(AssessmentEntity a) {
        return new AssessmentSummaryResponse(
                a.getId(),
                a.getCourseId(),
                a.getLessonId(),
                a.getTitle(),
                a.getDescription(),
                a.getMode(),
                a.getStatus(),
                a.getTimeLimitMinutes(),
                a.getMaxAttempts(),
                a.getTotalPoints(),
                a.isGradesPublished(),
                a.getCreatedAt());
    }
}