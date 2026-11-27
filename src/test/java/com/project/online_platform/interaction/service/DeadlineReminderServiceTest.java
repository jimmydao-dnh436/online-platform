package com.project.online_platform.interaction.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import com.project.online_platform.interaction.dto.request.CreateDeadlineReminderRequest;
import com.project.online_platform.interaction.dto.response.DeadlineReminderResponse;
import com.project.online_platform.interaction.entity.DeadlineReminderEntity;
import com.project.online_platform.interaction.exception.InteractionErrors;
import com.project.online_platform.interaction.repository.DeadlineReminderRepository;
import com.project.online_platform.shared.error.ApiException;

/** FR-INT-09: deadline reminders. */
class DeadlineReminderServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-29T10:00:00Z");

    private final DeadlineReminderRepository reminders = mock(DeadlineReminderRepository.class);
    private final DiscussionAccess access = mock(DiscussionAccess.class);
    private final EnrolmentRecipients recipients = mock(EnrolmentRecipients.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final DeadlineReminderService service = new DeadlineReminderService(reminders, access, recipients,
            notifications, Clock.fixed(NOW, ZoneOffset.UTC));

    private final UUID courseId = UUID.randomUUID();
    private final UUID instructor = UUID.randomUUID();

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    @Test
    void createsADeadline() {
        when(reminders.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        Instant dueAt = NOW.plus(Duration.ofDays(3));

        DeadlineReminderResponse response = service.create(instructor, courseId,
                new CreateDeadlineReminderRequest("  Final exam  ", dueAt));

        assertEquals("Final exam", response.title());
        assertEquals(dueAt, response.dueAt());
        assertNull(response.remindedAt());
    }

    @Test
    void rejectsAPastDeadline() {
        assertCode("VALIDATION_ERROR", () -> service.create(instructor, courseId,
                new CreateDeadlineReminderRequest("Yesterday", NOW.minusSeconds(60))));
    }

    @Test
    void onlyTheCourseTeamCreatesDeadlines() {
        doThrow(InteractionErrors.notCourseManager()).when(access).requireCourseManager(instructor, courseId);

        assertCode("NOT_COURSE_TEAM", () -> service.create(instructor, courseId,
                new CreateDeadlineReminderRequest("Final", NOW.plusSeconds(3600))));
    }

    @Test
    void theHourlyScanRemindsLearnersOnce() {
        DeadlineReminderEntity reminder = DeadlineReminderEntity.create(courseId, instructor, "Final",
                NOW.plus(Duration.ofHours(12)), NOW);
        when(reminders.findByRemindedAtIsNullAndDueAtBetweenOrderByDueAtAsc(NOW,
                NOW.plus(Duration.ofHours(24)))).thenReturn(List.of(reminder));
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        when(recipients.ofCourse(courseId)).thenReturn(List.of(first, second));

        service.sendDueSoonReminders();

        assertEquals(NOW, reminder.getRemindedAt());
        verify(notifications).notifyDeadline(first, reminder);
        verify(notifications).notifyDeadline(second, reminder);
    }
}
