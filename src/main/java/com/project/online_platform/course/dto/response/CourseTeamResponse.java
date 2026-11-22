package com.project.online_platform.course.dto.response;

import java.util.List;
import java.util.UUID;

/**
 * The owner and the teaching assistants of one course. The owner is kept in
 * {@code courses.instructor_id}; {@code members} contains only non-owner assistants.
 */
public record CourseTeamResponse(
        UUID courseId,
        UUID ownerId,
        List<CourseTeamMemberResponse> members
) {
}
