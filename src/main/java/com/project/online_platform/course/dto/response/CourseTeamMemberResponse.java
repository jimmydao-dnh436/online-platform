package com.project.online_platform.course.dto.response;

import java.time.Instant;
import java.util.UUID;

/**
 * One teaching assistant of a course. {@code displayName} and {@code username} are null when the account was deleted;
 * they are never used for authorization. The email address is not returned.
 */
public record CourseTeamMemberResponse(
        UUID userId,
        boolean canGrade,
        UUID addedBy,
        Instant addedAt,
        String displayName,
        String username
) {
}
