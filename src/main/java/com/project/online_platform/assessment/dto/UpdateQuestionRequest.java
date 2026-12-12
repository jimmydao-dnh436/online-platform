package com.project.online_platform.assessment.dto;

import java.math.BigDecimal;

import com.project.online_platform.assessment.model.QuestionType;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

/**
 * Partial update of a question of a DRAFT assessment: a field that is absent (null) keeps its value. For the optional
 * text fields ({@code optionsJson}, {@code correctAnswer}, {@code explanation}) a blank string clears the value, which
 * is how a multiple-choice question is turned into an essay. The result must still satisfy the creation rules.
 */
public record UpdateQuestionRequest(
        @Positive Integer questionOrder,
        QuestionType questionType,
        @Pattern(regexp = ".*\\S.*", message = "must not be blank") String content,
        String optionsJson,
        String correctAnswer,
        String explanation,
        @DecimalMin("0.01") @Digits(integer = 4, fraction = 2) BigDecimal points) {
}
