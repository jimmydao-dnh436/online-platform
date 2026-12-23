package com.project.online_platform.assessment.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * @param expectedVersion the attempt {@code version} the grader was looking at; a different current version means
 *                        somebody else changed the attempt in between, and the request is refused
 */
public record GradeEssayRequest(
        @NotNull @Min(0) Long expectedVersion,
        @NotEmpty List<@NotNull @Valid QuestionGrade> grades) {

    public record QuestionGrade(
            @NotNull UUID questionId,
            @NotNull @DecimalMin("0.00") @Digits(integer = 4, fraction = 2) BigDecimal earnedPoints,
            @Size(max = 5000) String instructorFeedback) {
    }
}