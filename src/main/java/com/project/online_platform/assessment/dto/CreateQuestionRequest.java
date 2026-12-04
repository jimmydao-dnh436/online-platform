package com.project.online_platform.assessment.dto;

import java.math.BigDecimal;

import com.project.online_platform.assessment.model.QuestionType;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateQuestionRequest(
        int questionOrder,
        @NotNull QuestionType questionType,
        @NotBlank String content,
        String optionsJson,
        String correctAnswer,
        String explanation,
        @NotNull @DecimalMin("0.01") BigDecimal points) {
}