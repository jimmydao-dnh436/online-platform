package com.project.online_platform.assessment.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Partial update of a DRAFT assessment: a field that is absent (null) keeps its value. The mode and the course cannot
 * be changed here. A blank {@code description} clears it.
 * <p>
 * JSON cannot tell an absent field from {@code null} once it is bound to a record, so "no limit" is asked for with an
 * explicit flag: {@code clearTimeLimitMinutes} removes the time limit and {@code clearMaxAttempts} removes the attempt
 * limit (null means unlimited for both). A flag together with a value for the same field is contradictory and is
 * refused. {@code false} or an absent flag changes nothing, so existing clients behave as before.
 */
public record UpdateAssessmentRequest(
        @Size(max = 200) @Pattern(regexp = ".*\\S.*", message = "must not be blank") String title,
        String description,
        @Positive Integer timeLimitMinutes,
        @Positive Integer maxAttempts,
        Boolean clearTimeLimitMinutes,
        Boolean clearMaxAttempts) {
}
