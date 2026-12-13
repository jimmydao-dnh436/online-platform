package com.project.online_platform.interaction.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import com.project.online_platform.interaction.entity.CommentEntity;
import com.project.online_platform.interaction.entity.ContentReportEntity;
import com.project.online_platform.interaction.entity.ReportStatus;
import com.project.online_platform.interaction.repository.CommentRepository;
import com.project.online_platform.interaction.repository.ContentReportRepository;
import com.project.online_platform.shared.contract.ContentReportView;
import com.project.online_platform.shared.error.ApiException;

/** UC-ADM-03 / FR-INT-06: administrators resolve reports (BR-INT-02). */
class ContentModerationServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-29T10:00:00Z");

    private final ContentReportRepository reports = mock(ContentReportRepository.class);
    private final CommentRepository comments = mock(CommentRepository.class);
    private final CommentRemovalService removal = mock(CommentRemovalService.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final ContentModerationService service = new ContentModerationService(reports, comments, removal,
            notifications, Clock.fixed(NOW, ZoneOffset.UTC));

    private final UUID courseId = UUID.randomUUID();
    private final UUID lessonId = UUID.randomUUID();
    private final UUID admin = UUID.randomUUID();

    private CommentEntity comment;
    private ContentReportEntity report;

    private void openReport() {
        comment = CommentEntity.post(lessonId, courseId, UUID.randomUUID(), null,
                "an insulting comment", NOW);
        report = ContentReportEntity.open(comment.getId(), UUID.randomUUID(), "abuse", NOW);
        when(comments.findById(comment.getId())).thenReturn(Optional.of(comment));
        when(reports.findById(report.getId())).thenReturn(Optional.of(report));
    }

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    @Test
    void removeContentResolvesTheReportAndRemovesTheComment() {
        openReport();

        ContentReportView view = service.resolve(report.getId(), true, admin, "insult");

        assertEquals(ReportStatus.RESOLVED.name(), view.status());
        assertEquals("an insulting comment", view.commentExcerpt());
        verify(removal).remove(comment, admin);
        verify(notifications).notifyCommentRemoved(comment, admin, "insult");
        verify(notifications).notifyReportResolved(report, true);
    }

    @Test
    void dismissLeavesTheCommentVisible() {
        openReport();

        ContentReportView view = service.resolve(report.getId(), false, admin, null);

        assertEquals(ReportStatus.DISMISSED.name(), view.status());
        verifyNoInteractions(removal);
        verify(notifications, never()).notifyCommentRemoved(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        verify(notifications).notifyReportResolved(report, false);
    }

    @Test
    void aReportCanOnlyBeResolvedOnce() {
        openReport();
        service.resolve(report.getId(), false, admin, null);

        assertCode("REPORT_ALREADY_RESOLVED", () -> service.resolve(report.getId(), true, admin, null));

        // The second call changed nothing: still DISMISSED, one notification, the comment never removed.
        assertEquals(ReportStatus.DISMISSED, report.getStatus());
        verify(notifications, times(1)).notifyReportResolved(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyBoolean());
        verifyNoInteractions(removal);
    }

    @Test
    void anAdminWhoLosesTheVersionCheckCausesNoRemovalAndNoNotification() {
        openReport();
        // Another administrator decided this report after it was loaded: the UPDATE matches no row.
        when(reports.saveAndFlush(report)).thenThrow(
                new org.springframework.orm.ObjectOptimisticLockingFailureException(ContentReportEntity.class,
                        report.getId()));

        assertCode("REPORT_ALREADY_RESOLVED", () -> service.resolve(report.getId(), true, admin, "insult"));

        // The conflict surfaced before any side effect ran.
        verifyNoInteractions(removal, notifications);
    }

    @Test
    void theDecisionIsFlushedBeforeTheCommentIsRemoved() {
        openReport();

        service.resolve(report.getId(), true, admin, "insult");

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(reports, removal, notifications);
        order.verify(reports).saveAndFlush(report);
        order.verify(removal).remove(comment, admin);
        order.verify(notifications).notifyReportResolved(report, true);
    }

    @Test
    void unknownReportIsNotFound() {
        when(reports.findById(org.mockito.ArgumentMatchers.any())).thenReturn(Optional.empty());

        assertCode("REPORT_NOT_FOUND", () -> service.resolve(UUID.randomUUID(), true, admin, null));
    }

    @Test
    void reportsAreFilteredByStatusAndExcerptIsCapped() {
        openReport();
        String longText = "x".repeat(500);
        comment.edit(longText, NOW);
        PageRequest pageable = PageRequest.of(0, 20);
        when(reports.findByStatusOrderByCreatedAtAsc(ReportStatus.OPEN, pageable))
                .thenReturn(new PageImpl<>(List.of(report)));

        Page<ContentReportView> page = service.findReports(null, pageable);

        assertEquals(1, page.getTotalElements());
        assertEquals(200, page.getContent().get(0).commentExcerpt().length());
        assertCode("VALIDATION_ERROR", () -> service.findReports("WHATEVER", pageable));
    }
}
