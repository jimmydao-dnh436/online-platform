package com.project.online_platform.course.dto.request;

import jakarta.validation.constraints.NotNull;

/** Change the grading permission of one teaching assistant. */
public record UpdateCourseTeamMemberRequest(
        @NotNull(message = "canGrade is required")
        Boolean canGrade
) {
}
