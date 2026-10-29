package com.project.online_platform.interaction.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import com.project.online_platform.interaction.dto.request.ReportCommentRequest;
import com.project.online_platform.interaction.dto.response.ReportResponse;
import com.project.online_platform.interaction.entity.CommentEntity;
import com.project.online_platform.interaction.entity.ReportStatus;
import com.project.online_platform.interaction.exception.InteractionErrors;
import com.project.online_platform.interaction.repository.CommentRepository;
import com.project.online_platform.interaction.repository.ContentReportRepository;
import com.project.online_platform.shared.error.ApiException;

/** UC-INT-03: report inappropriate content (FR-INT-06). */
class ReportServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-29T10:00:00Z");

    private final ContentReportRepository reports = mock(ContentReportRepository.class);
    private final CommentRepository comments = mock(CommentRepository.class);
    private final DiscussionAccess access = mock(DiscussionAccess.class);
    private final ReportService service = new ReportService(reports, comments, access,
            Clock.fixed(NOW, ZoneOffset.UTC));

    private final UUID courseId = UUID.randomUUID();
    private final UUID lessonId = UUID.randomUUID();
    private final UUID reporter = UUID.randomUUID();

    private CommentEntity existing(UUID authorId) {
        CommentEntity comment = CommentEntity.post(lessonId, courseId, authorId, null, "bad words", NOW);
        when(comments.findById(comment.getId())).thenReturn(Optional.of(comment));
        return comment;
    }

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    @Test
    void opensAReport() {
        CommentEntity comment = existing(UUID.randomUUID());
        when(reports.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        ReportResponse response = service.report(reporter, false, comment.getId(),
                new ReportCommentRequest("  insult  "));

        assertEquals(comment.getId(), response.commentId());
        assertEquals("insult", response.reason());
        assertEquals(ReportStatus.OPEN.name(), response.status());
        verify(reports).save(any());
    }

    @Test
    void rejectsReportingOwnComment() {
        CommentEntity comment = existing(reporter);

        assertCode("CANNOT_REPORT_OWN_COMMENT",
                () -> service.report(reporter, false, comment.getId(), new ReportCommentRequest("mine")));
    }

    @Test
    void rejectsADuplicateOpenReport() {
        CommentEntity comment = existing(UUID.randomUUID());
        when(reports.existsByCommentIdAndReporterIdAndStatus(comment.getId(), reporter, ReportStatus.OPEN))
                .thenReturn(true);

        assertCode("ALREADY_REPORTED",
                () -> service.report(reporter, false, comment.getId(), new ReportCommentRequest("again")));
    }

    @Test
    void onlyParticipantsMayReport() {
        CommentEntity comment = existing(UUID.randomUUID());
        org.mockito.Mockito.doThrow(InteractionErrors.discussionForbidden()).when(access)
                .requireParticipant(reporter, false, courseId);

        assertCode("DISCUSSION_FORBIDDEN",
                () -> service.report(reporter, false, comment.getId(), new ReportCommentRequest("spam")));
    }

    @Test
    void removedCommentsCannotBeReported() {
        CommentEntity comment = existing(UUID.randomUUID());
        comment.remove(UUID.randomUUID(), NOW);

        assertCode("COMMENT_NOT_FOUND",
                () -> service.report(reporter, false, comment.getId(), new ReportCommentRequest("spam")));
    }
}
