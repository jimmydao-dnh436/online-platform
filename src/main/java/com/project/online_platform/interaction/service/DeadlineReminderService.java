package com.project.online_platform.interaction.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.interaction.dto.request.CreateDeadlineReminderRequest;
import com.project.online_platform.interaction.dto.response.DeadlineReminderResponse;
import com.project.online_platform.interaction.entity.DeadlineReminderEntity;
import com.project.online_platform.interaction.exception.InteractionErrors;
import com.project.online_platform.interaction.repository.DeadlineReminderRepository;

/** FR-INT-09: the course team sets a deadline and learners receive a reminder 24 hours before it. */
@Service
@Transactional
public class DeadlineReminderService {

    private static final Duration REMINDER_WINDOW = Duration.ofHours(24);

    private final DeadlineReminderRepository reminders;
    private final DiscussionAccess access;
    private final EnrolmentRecipients recipients;
    private final NotificationService notifications;
    private final Clock clock;

    public DeadlineReminderService(DeadlineReminderRepository reminders, DiscussionAccess access,
            EnrolmentRecipients recipients, NotificationService notifications, Clock clock) {
        this.reminders = reminders;
        this.access = access;
        this.recipients = recipients;
        this.notifications = notifications;
        this.clock = clock;
    }

    public DeadlineReminderResponse create(UUID userId, UUID courseId, CreateDeadlineReminderRequest request) {
        access.requireCourseManager(userId, courseId);
        Instant now = clock.instant();
        if (!request.dueAt().isAfter(now)) {
            throw InteractionErrors.invalidDeadline("must be in the future");
        }
        DeadlineReminderEntity reminder = reminders.save(DeadlineReminderEntity.create(
                courseId, userId, request.title().trim(), request.dueAt(), now));
        return DeadlineReminderResponse.from(reminder);
    }

    /** Hourly scan: everything due in the next 24 hours is announced once. */
    @Scheduled(fixedDelayString = "${app.interaction.deadline-scan-ms:3600000}",
            initialDelayString = "${app.interaction.deadline-initial-delay-ms:60000}")
    public void sendDueSoonReminders() {
        Instant now = clock.instant();
        List<DeadlineReminderEntity> due = reminders.findByRemindedAtIsNullAndDueAtBetweenOrderByDueAtAsc(
                now, now.plus(REMINDER_WINDOW));
        for (DeadlineReminderEntity reminder : due) {
            recipients.ofCourse(reminder.getCourseId())
                    .forEach(learnerId -> notifications.notifyDeadline(learnerId, reminder));
            reminder.markReminded(now);
        }
    }
}
