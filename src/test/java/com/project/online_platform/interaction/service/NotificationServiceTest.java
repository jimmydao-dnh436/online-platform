package com.project.online_platform.interaction.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;

import com.project.online_platform.interaction.dto.request.UpdateNotificationPreferencesRequest;
import com.project.online_platform.interaction.dto.response.NotificationPreferenceResponse;
import com.project.online_platform.interaction.dto.response.NotificationResponse;
import com.project.online_platform.interaction.entity.DeadlineReminderEntity;
import com.project.online_platform.interaction.entity.NotificationEntity;
import com.project.online_platform.interaction.entity.NotificationPreferenceEntity;
import com.project.online_platform.interaction.entity.NotificationType;
import com.project.online_platform.interaction.repository.NotificationPreferenceRepository;
import com.project.online_platform.interaction.repository.NotificationRepository;
import com.project.online_platform.shared.error.ApiException;

/** FR-INT-07, FR-INT-08, FR-INT-10, FR-INT-12: notifications, read state and preferences. */
class NotificationServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-29T10:00:00Z");

    private final NotificationRepository notifications = mock(NotificationRepository.class);
    private final NotificationPreferenceRepository preferences = mock(NotificationPreferenceRepository.class);
    private final EmailNotifier email = mock(EmailNotifier.class);
    private final NotificationService service = new NotificationService(notifications, preferences, email,
            Clock.fixed(NOW, ZoneOffset.UTC));

    private final UUID userId = UUID.randomUUID();

    NotificationServiceTest() {
        when(notifications.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private NotificationPreferenceEntity preferencesOf(boolean inApp, boolean emailEnabled, boolean deadlines,
            boolean announcements) {
        NotificationPreferenceEntity entity = NotificationPreferenceEntity.defaults(userId, NOW);
        entity.update(inApp, emailEnabled, deadlines, announcements, NOW);
        when(preferences.findById(userId)).thenReturn(Optional.of(entity));
        return entity;
    }

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    @Test
    void aNotificationIsStoredInAppAndEmailed() {
        service.notify(userId, NotificationType.COURSE_COMPLETED, "Course completed", "Well done", "/courses/x",
                null);

        ArgumentCaptor<NotificationEntity> saved = ArgumentCaptor.forClass(NotificationEntity.class);
        verify(notifications).save(saved.capture());
        assertEquals(userId, saved.getValue().getUserId());
        assertEquals(NotificationType.COURSE_COMPLETED, saved.getValue().getType());
        assertEquals(NOW, saved.getValue().getCreatedAt());
        verify(email).send(userId, "Course completed", "Well done");
    }

    @Test
    void inAppCanBeDisabledWhileEmailStaysOn() {
        preferencesOf(false, true, true, true);

        service.notify(userId, NotificationType.COURSE_COMPLETED, "Title", "Body", null, null);

        verify(notifications, never()).save(any());
        verify(email).send(userId, "Title", "Body");
    }

    @Test
    void emailCanBeDisabledWhileInAppStaysOn() {
        preferencesOf(true, false, true, true);

        service.notify(userId, NotificationType.COURSE_COMPLETED, "Title", "Body", null, null);

        verify(notifications).save(any());
        verify(email, never()).send(any(), any(), any());
    }

    @Test
    void deadlineRemindersFollowThePreference() {
        preferencesOf(true, true, false, true);
        DeadlineReminderEntity reminder = DeadlineReminderEntity.create(UUID.randomUUID(), UUID.randomUUID(),
                "Assignment", NOW.plusSeconds(3600), NOW);

        service.notifyDeadline(userId, reminder);

        verify(notifications, never()).save(any());
        verify(email, never()).send(any(), any(), any());
    }

    @Test
    void markReadOnlyWorksForTheOwner() {
        NotificationEntity notification = NotificationEntity.create(userId, NotificationType.COURSE_COMPLETED,
                "Title", "Body", null, null, NOW);
        when(notifications.findById(notification.getId())).thenReturn(Optional.of(notification));

        NotificationResponse response = service.markRead(userId, notification.getId());

        assertEquals(NOW, response.readAt());
        assertCode("NOTIFICATION_NOT_FOUND", () -> service.markRead(UUID.randomUUID(), notification.getId()));
    }

    @Test
    void markAllReadReturnsTheChangedRows() {
        when(notifications.markAllRead(userId, NOW)).thenReturn(3);

        assertEquals(3, service.markAllRead(userId));
    }

    @Test
    void partialPreferenceUpdateKeepsTheOtherValues() {
        NotificationPreferenceEntity current = preferencesOf(true, true, true, true);
        when(preferences.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        NotificationPreferenceResponse response = service.updatePreferences(userId,
                new UpdateNotificationPreferencesRequest(null, false, null, null));

        assertEquals(true, response.inApp());
        assertEquals(false, response.email());
        assertEquals(true, response.deadlineReminders());
        assertEquals(true, response.courseAnnouncements());
    }

    @Test
    void defaultsAreReturnedWhenNoPreferenceRowExists() {
        when(preferences.findById(userId)).thenReturn(Optional.empty());

        NotificationPreferenceResponse response = service.getPreferences(userId);

        assertEquals(true, response.inApp());
        assertEquals(true, response.email());
        assertNotNull(response);
    }
}
