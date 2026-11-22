package com.project.online_platform.course.dto.response;

import java.time.Instant;
import java.util.UUID;

/**
 * One teaching assistant of a course. {@code displayName} and {@code email} stay null until the
 * auth module exposes an account directory; they are never used for authorization.
 */
public record CourseTeamMemberResponse(
        UUID userId,
        boolean canGrade,
        UUID addedBy,
        Instant addedAt,
        String displayName,
        String email
) {
}
