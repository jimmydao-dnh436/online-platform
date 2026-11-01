package com.project.online_platform.admin;

import java.time.Instant;
import java.util.UUID;

/** Events published by the Administration module (the Interaction module may notify users, BR-INT-03). */
public final class AdminEvents {

    private AdminEvents() {
    }

    /** An administrator hid a course: its owner should be told (BR-INT-03). */
    public record CourseHiddenByAdmin(UUID courseId, UUID ownerId, UUID adminId, String reason, Instant occurredAt) {
    }

    /** An administrator locked or unlocked an account. */
    public record AccountStatusChanged(UUID userId, String newStatus, UUID adminId, String reason,
            Instant occurredAt) {
    }
}
