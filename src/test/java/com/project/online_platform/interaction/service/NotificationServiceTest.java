package com.project.online_platform.interaction.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.project.online_platform.interaction.entity.CourseAnnouncementEntity;
import com.project.online_platform.interaction.entity.NotificationEntity;
import com.project.online_platform.interaction.entity.NotificationType;
import com.project.online_platform.interaction.repository.DeadlineReminderClaims;
import com.project.online_platform.interaction.repository.DeadlineReminderClaims.ClaimedReminder;
import com.project.online_platform.interaction.repository.NotificationInserts;
import com.project.online_platform.interaction.repository.NotificationPreferenceRepository;
import com.project.online_platform.interaction.repository.NotificationRepository;

/** FR-INT-07, FR-INT-10, FR-INT-12: how notifications are created. */
class NotificationServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-29T10:00:00Z");

    private final NotificationRepository notifications = mock(NotificationRepository.class);
    private final DeadlineReminderClaims deadlineClaims = mock(DeadlineReminderClaims.class);
    private final NotificationService service = new NotificationService(notifications, deadlineClaims,
            mock(NotificationInserts.class), Clock.fixed(NOW, ZoneOffset.UTC),
            // No stored preference rows: every user has the defaults (both types on, email off).
            new NotificationPreferenceGate(mock(NotificationPreferenceRepository.class), mock(EmailNotifier.class)));

    @Test
    @SuppressWarnings("unchecked")
    void announcementIsSavedForAllRecipientsWithOneSaveAll() {
        UUID courseId = UUID.randomUUID();
        CourseAnnouncementEntity announcement = CourseAnnouncementEntity.publish(courseId, UUID.randomUUID(),
                "Midterm", "Room 101", NOW);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();

        service.notifyCourseAnnouncement(List.of(first, second), announcement);

        ArgumentCaptor<Iterable<NotificationEntity>> saved = ArgumentCaptor.forClass(Iterable.class);
        verify(notifications).saveAll(saved.capture());
        List<NotificationEntity> rows = (List<NotificationEntity>) saved.getValue();
        assertEquals(List.of(first, second), rows.stream().map(NotificationEntity::getUserId).toList());
        assertTrue(rows.stream().allMatch(row -> row.getType() == NotificationType.COURSE_ANNOUNCEMENT
                && announcement.getId().equals(row.getReferenceId()) && row.getTitle().equals("Midterm")));
    }

    @Test
    void newNotificationsAreNewForSpringDataSoSaveAllInsertsWithoutASelect() {
        NotificationEntity created = NotificationEntity.create(UUID.randomUUID(), NotificationType.ACCOUNT_STATUS,
                "t", "m", null, null, NOW);

        assertTrue(created.isNew());
    }

    @Test
    void deadlineNotificationsGoThroughTheIdempotentInsert() {
        UUID courseId = UUID.randomUUID();
        ClaimedReminder reminder = new ClaimedReminder(UUID.randomUUID(), courseId, "Final", NOW.plusSeconds(3600));
        List<UUID> users = List.of(UUID.randomUUID());
        when(deadlineClaims.insertNotifications(any(), any(), any(), any(), any(), any())).thenReturn(1);

        int created = service.notifyDeadline(users, reminder);

        assertEquals(1, created);
        verify(deadlineClaims).insertNotifications(eq(users), eq(reminder.id()),
                eq("Deadline approaching: Final"), eq("Due at " + reminder.dueAt()),
                eq("/courses/" + courseId + "/deadlines"), eq(NOW));
        assertFalse(users.isEmpty());
    }
}
