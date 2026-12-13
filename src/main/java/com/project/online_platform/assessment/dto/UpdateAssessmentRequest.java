package com.project.online_platform.assessment.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Partial update of a DRAFT assessment: a field that is absent (null) keeps its value. The mode and the course cannot
 * be changed here. A blank {@code description} clears it.
 */
public record UpdateAssessmentRequest(
        @Size(max = 200) @Pattern(regexp = ".*\\S.*", message = "must not be blank") String title,
        String description,
        @Positive Integer timeLimitMinutes,
        @Positive Integer maxAttempts) {
}
