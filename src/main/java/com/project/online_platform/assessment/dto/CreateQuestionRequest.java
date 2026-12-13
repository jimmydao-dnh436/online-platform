package com.project.online_platform.assessment.dto;

import java.math.BigDecimal;

import com.project.online_platform.assessment.model.QuestionType;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateQuestionRequest(
        @Positive int questionOrder,
        @NotNull QuestionType questionType,
        @NotBlank String content,
        String optionsJson,
        String correctAnswer,
        String explanation,
        @NotNull @DecimalMin("0.01") @Digits(integer = 4, fraction = 2) BigDecimal points) {
}