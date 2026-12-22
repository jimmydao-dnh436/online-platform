package com.project.online_platform.interaction.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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
import org.springframework.transaction.PlatformTransactionManager;

import com.project.online_platform.interaction.dto.request.CreateDeadlineReminderRequest;
import com.project.online_platform.interaction.dto.response.DeadlineReminderResponse;
import com.project.online_platform.interaction.exception.InteractionErrors;
import com.project.online_platform.interaction.repository.DeadlineReminderClaims;
import com.project.online_platform.interaction.repository.DeadlineReminderClaims.ClaimedReminder;
import com.project.online_platform.interaction.repository.DeadlineReminderRepository;
import com.project.online_platform.shared.error.ApiException;

/** FR-INT-09: deadline reminders. */
class DeadlineReminderServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-29T10:00:00Z");

    private final DeadlineReminderRepository reminders = mock(DeadlineReminderRepository.class);
    private final DiscussionAccess access = mock(DiscussionAccess.class);
    private final EnrolmentRecipients recipients = mock(EnrolmentRecipients.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final DeadlineReminderClaims claims = mock(DeadlineReminderClaims.class);
    // A mock transaction manager is enough here: the unit test checks the control flow, and the
    // PostgreSQL test (DeadlineReminderPostgresTest) checks what really commits and rolls back.
    private final DeadlineReminderService service = new DeadlineReminderService(reminders, claims, access, recipients,
            notifications, Clock.fixed(NOW, ZoneOffset.UTC), mock(PlatformTransactionManager.class),
            Duration.ofHours(1).toMillis());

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
    void theScanClaimsDeliversAndMarksEachReminder() {
        ClaimedReminder reminder = claimed("Final");
        when(claims.claimDue(NOW, NOW.plus(Duration.ofHours(24)), NOW.minus(DeadlineReminderService.STALE_CLAIM), 50))
                .thenReturn(List.of(reminder)).thenReturn(List.of());
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        when(recipients.ofCourse(courseId)).thenReturn(List.of(first, second));
        stillUnchanged(reminder);

        int delivered = service.scan();

        assertEquals(1, delivered);
        verify(notifications).notifyDeadline(List.of(first, second), reminder);
        verify(claims).markReminded(reminder.id(), NOW);
    }

    @Test
    void aFailingReminderDoesNotStopTheOthers() {
        ClaimedReminder broken = claimed("Broken");
        UUID otherCourse = UUID.randomUUID();
        ClaimedReminder healthy = new ClaimedReminder(UUID.randomUUID(), otherCourse, "Healthy",
                NOW.plus(Duration.ofHours(5)));
        when(claims.claimDue(any(), any(), any(), anyInt()))
                .thenReturn(List.of(broken, healthy)).thenReturn(List.of());
        when(recipients.ofCourse(courseId)).thenThrow(new IllegalStateException("learning module down"));
        UUID learner = UUID.randomUUID();
        when(recipients.ofCourse(otherCourse)).thenReturn(List.of(learner));
        stillUnchanged(broken, healthy);

        int delivered = service.scan();

        assertEquals(1, delivered);
        verify(notifications).notifyDeadline(List.of(learner), healthy);
        verify(claims).markReminded(healthy.id(), NOW);
        // The broken one is neither notified nor marked: it keeps its claim and is retried when the claim goes stale.
        verify(claims, never()).markReminded(eq(broken.id()), any());
        verify(notifications, never()).notifyDeadline(any(), eq(broken));
    }

    @Test
    void theScanKeepsClaimingUntilNothingIsLeft() {
        ClaimedReminder first = claimed("A");
        ClaimedReminder second = claimed("B");
        when(claims.claimDue(any(), any(), any(), anyInt()))
                .thenReturn(List.of(first)).thenReturn(List.of(second)).thenReturn(List.of());
        when(recipients.ofCourse(courseId)).thenReturn(List.of(UUID.randomUUID()));
        stillUnchanged(first, second);

        assertEquals(2, service.scan());
    }

    @Test
    void theScheduledEntryPointRunsAScan() {
        when(claims.claimDue(any(), any(), any(), anyInt())).thenReturn(List.of());

        service.sendDueSoonReminders();

        verify(claims).claimDue(any(), any(), any(), anyInt());
    }

    /** The row read again at delivery time is the row that was claimed. */
    private void stillUnchanged(ClaimedReminder... reminders) {
        for (ClaimedReminder reminder : reminders) {
            when(claims.lockUnsent(reminder.id())).thenReturn(java.util.Optional.of(reminder));
        }
    }

    @Test
    void aDeadlineWithinTheScanIntervalIsRefused() {
        assertCode("DEADLINE_TOO_SOON", () -> service.create(instructor, courseId,
                new CreateDeadlineReminderRequest("Soon", NOW.plus(Duration.ofHours(1)))));
    }

    private ClaimedReminder claimed(String title) {
        return new ClaimedReminder(UUID.randomUUID(), courseId, title, NOW.plus(Duration.ofHours(12)));
    }

    // ---- list, edit, delete (owner only, and only while the reminder is not sent)

    private final UUID reminderId = UUID.randomUUID();

    @Test
    void editingAfterTheReminderWasSentAnswersAlreadySent() {
        when(reminders.updateIfNotSent(reminderId, courseId, "New", null)).thenReturn(0);
        when(reminders.findByIdAndCourseId(reminderId, courseId)).thenReturn(java.util.Optional.of(
                com.project.online_platform.interaction.entity.DeadlineReminderEntity.create(courseId, instructor, "Old",
                        NOW.plusSeconds(60), NOW)));

        assertCode("DEADLINE_REMINDER_ALREADY_SENT", () -> service.update(instructor, courseId, reminderId,
                new com.project.online_platform.interaction.dto.request.UpdateDeadlineReminderRequest(" New ", null)));
    }

    @Test
    void editingOrDeletingAMissingReminderAnswersNotFound() {
        when(reminders.updateIfNotSent(any(), any(), any(), any())).thenReturn(0);
        when(reminders.deleteIfNotSent(reminderId, courseId)).thenReturn(0);
        when(reminders.findByIdAndCourseId(reminderId, courseId)).thenReturn(java.util.Optional.empty());

        assertCode("DEADLINE_REMINDER_NOT_FOUND", () -> service.update(instructor, courseId, reminderId,
                new com.project.online_platform.interaction.dto.request.UpdateDeadlineReminderRequest("x", null)));
        assertCode("DEADLINE_REMINDER_NOT_FOUND", () -> service.delete(instructor, courseId, reminderId));
    }

    @Test
    void aDueDateInThePastIsRefusedBeforeAnythingIsWritten() {
        assertCode("VALIDATION_ERROR", () -> service.update(instructor, courseId, reminderId,
                new com.project.online_platform.interaction.dto.request.UpdateDeadlineReminderRequest(null,
                        NOW.minusSeconds(1))));

        verify(reminders, never()).updateIfNotSent(any(), any(), any(), any());
    }

    @Test
    void aCallerWhoDoesNotManageTheCourseTouchesNothing() {
        org.mockito.Mockito.doThrow(InteractionErrors.notCourseManager()).when(access)
                .requireCourseManager(instructor, courseId);

        assertCode("NOT_COURSE_TEAM", () -> service.list(instructor, courseId,
                org.springframework.data.domain.PageRequest.of(0, 20)));
        assertCode("NOT_COURSE_TEAM", () -> service.delete(instructor, courseId, reminderId));
        verify(reminders, never()).deleteIfNotSent(any(), any());
    }

    @Test
    void deletingAnUnsentReminderSucceedsSilently() {
        when(reminders.deleteIfNotSent(reminderId, courseId)).thenReturn(1);

        service.delete(instructor, courseId, reminderId);

        verify(reminders).deleteIfNotSent(reminderId, courseId);
    }
}
