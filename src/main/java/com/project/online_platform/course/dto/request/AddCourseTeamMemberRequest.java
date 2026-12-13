package com.project.online_platform.course.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

/** Add a teaching assistant to a course. Only the course owner may call this endpoint. */
public record AddCourseTeamMemberRequest(
        @NotNull(message = "User is required")
        UUID userId,

        Boolean canGrade
) {
}
