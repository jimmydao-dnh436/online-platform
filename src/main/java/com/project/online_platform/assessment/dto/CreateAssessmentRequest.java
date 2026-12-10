package com.project.online_platform.assessment.dto;

import java.util.UUID;

import com.project.online_platform.assessment.model.AssessmentMode;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateAssessmentRequest(
        UUID lessonId,
        @NotBlank @Size(max = 200) String title,
        String description,
        @NotNull AssessmentMode mode,
        @Positive Integer timeLimitMinutes,
        @Positive Integer maxAttempts) {
}