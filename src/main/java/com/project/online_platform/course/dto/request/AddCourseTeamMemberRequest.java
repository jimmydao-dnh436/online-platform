package com.project.online_platform.course.dto.request;

import java.util.UUID;

/**
 * Add a teaching assistant to a course. Only the course owner may call this endpoint. Exactly one of
 * {@code userId}, {@code email} and {@code username} names the account.
 */
public record AddCourseTeamMemberRequest(
        UUID userId,
        String email,
        String username,
        Boolean canGrade
) {
}
