package com.project.online_platform.interaction.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.interaction.entity.DeadlineReminderEntity;

public record DeadlineReminderResponse(
        UUID id,
        UUID courseId,
        String title,
        Instant dueAt,
        Instant createdAt,
        Instant remindedAt) {

    public static DeadlineReminderResponse from(DeadlineReminderEntity reminder) {
        return new DeadlineReminderResponse(reminder.getId(), reminder.getCourseId(), reminder.getTitle(),
                reminder.getDueAt(), reminder.getCreatedAt(), reminder.getRemindedAt());
    }
}
