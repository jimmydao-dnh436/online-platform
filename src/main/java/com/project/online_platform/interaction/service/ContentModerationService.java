package com.project.online_platform.interaction.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.interaction.entity.CommentEntity;
import com.project.online_platform.interaction.entity.ContentReportEntity;
import com.project.online_platform.interaction.entity.ReportStatus;
import com.project.online_platform.interaction.exception.InteractionErrors;
import com.project.online_platform.interaction.repository.CommentRepository;
import com.project.online_platform.interaction.repository.ContentReportRepository;
import com.project.online_platform.shared.contract.ContentModeration;
import com.project.online_platform.shared.contract.ContentReportView;

/** Implements the contract the Administration module uses for UC-ADM-03 (FR-INT-06, BR-INT-02). */
@Service
@Transactional
public class ContentModerationService implements ContentModeration {

    private static final int EXCERPT_LENGTH = 200;

    private final ContentReportRepository reports;
    private final CommentRepository comments;
    private final CommentRemovalService removal;
    private final NotificationService notifications;
    private final Clock clock;

    public ContentModerationService(ContentReportRepository reports, CommentRepository comments,
            CommentRemovalService removal, NotificationService notifications, Clock clock) {
        this.reports = reports;
        this.comments = comments;
        this.removal = removal;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ContentReportView> findReports(String status, Pageable pageable) {
        ReportStatus requested = parseStatus(status);
        return reports.findByStatusOrderByCreatedAtAsc(requested, pageable).map(this::toView);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ContentReportView> findReport(UUID reportId) {
        return reports.findById(reportId).map(this::toView);
    }

    /** BR-INT-02: RESOLVED removes the comment, DISMISSED keeps it. */
    @Override
    public ContentReportView resolve(UUID reportId, boolean removeContent, UUID adminId, String note) {
        ContentReportEntity report = reports.findById(reportId)
                .orElseThrow(InteractionErrors::reportNotFound);
        if (report.getStatus() != ReportStatus.OPEN) {
            throw InteractionErrors.reportAlreadyResolved(report.getStatus().name());
        }

        Instant now = clock.instant();
        report.resolve(removeContent ? ReportStatus.RESOLVED : ReportStatus.DISMISSED, adminId, note, now);
        // Write the decision now, before the comment is removed and anyone is notified. If another administrator
        // decided this report after we loaded it, the version check fails here and nothing below runs, so the
        // loser causes no second removal, notification or audit entry. Without the flush the failure would only
        // appear at commit, in the caller's transaction, where this catch cannot map it.
        try {
            reports.saveAndFlush(report);
        } catch (OptimisticLockingFailureException ex) {
            throw InteractionErrors.reportDecidedConcurrently();
        }
        if (removeContent) {
            comments.findById(report.getCommentId()).filter(CommentEntity::isVisible).ifPresent(comment -> {
                removal.remove(comment, adminId);
                notifications.notifyCommentRemoved(comment, adminId,
                        note == null ? "Removed after a moderation report." : note);
            });
        }
        notifications.notifyReportResolved(report, removeContent);
        return toView(report);
    }

    private ContentReportView toView(ContentReportEntity report) {
        CommentEntity comment = comments.findById(report.getCommentId()).orElse(null);
        return new ContentReportView(
                report.getId(),
                report.getCommentId(),
                comment == null ? null : excerpt(comment.getContent()),
                comment == null ? null : comment.getAuthorId(),
                comment == null ? null : comment.getCourseId(),
                comment == null ? null : comment.getLessonId(),
                report.getReporterId(),
                report.getReason(),
                report.getStatus().name(),
                report.getCreatedAt(),
                report.getResolvedAt());
    }

    private static ReportStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return ReportStatus.OPEN;
        }
        try {
            return ReportStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw InteractionErrors.invalidReportStatus();
        }
    }

    private static String excerpt(String text) {
        if (text == null || text.length() <= EXCERPT_LENGTH) {
            return text;
        }
        return text.substring(0, EXCERPT_LENGTH);
    }
}
