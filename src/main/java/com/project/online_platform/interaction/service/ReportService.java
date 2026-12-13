package com.project.online_platform.interaction.service;

import java.time.Clock;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.interaction.dto.request.ReportCommentRequest;
import com.project.online_platform.interaction.dto.response.ReportResponse;
import com.project.online_platform.interaction.entity.CommentEntity;
import com.project.online_platform.interaction.entity.ContentReportEntity;
import com.project.online_platform.interaction.entity.ReportStatus;
import com.project.online_platform.interaction.exception.InteractionErrors;
import com.project.online_platform.interaction.exception.UniqueViolations;
import com.project.online_platform.interaction.repository.CommentRepository;
import com.project.online_platform.interaction.repository.ContentReportRepository;

/** UC-INT-03: report inappropriate content (FR-INT-06). */
@Service
@Transactional
public class ReportService {

    /** Partial unique index of migration V15: one OPEN report per (comment, reporter). */
    static final String OPEN_REPORT_INDEX = "uq_content_reports_open";

    private final ContentReportRepository reports;
    private final CommentRepository comments;
    private final DiscussionAccess access;
    private final Clock clock;

    public ReportService(ContentReportRepository reports, CommentRepository comments, DiscussionAccess access,
            Clock clock) {
        this.reports = reports;
        this.comments = comments;
        this.access = access;
        this.clock = clock;
    }

    public ReportResponse report(UUID userId, boolean admin, UUID commentId, ReportCommentRequest request) {
        CommentEntity comment = comments.findById(commentId)
                .filter(CommentEntity::isVisible)
                .orElseThrow(InteractionErrors::commentNotFound);
        access.requireParticipant(userId, admin, comment.getCourseId());

        if (comment.getAuthorId().equals(userId)) {
            throw InteractionErrors.cannotReportOwnComment();
        }
        if (reports.existsByCommentIdAndReporterIdAndStatus(commentId, userId, ReportStatus.OPEN)) {
            throw InteractionErrors.alreadyReported();
        }

        // The existsBy check above gives a friendly answer in the normal case but cannot stop two simultaneous
        // submissions: both see "no open report" and both insert. The unique index decides that race.
        try {
            ContentReportEntity report = reports.save(ContentReportEntity.open(commentId, userId,
                    request.reason().trim(), clock.instant()));
            // Flush inside the try so the violation surfaces here and not later at commit, outside this catch.
            reports.flush();
            return ReportResponse.from(report);
        } catch (DataIntegrityViolationException ex) {
            if (UniqueViolations.isViolationOf(ex, OPEN_REPORT_INDEX)) {
                // The other request won the insert. The transaction is already aborted by the database, so this
                // call must not write again; the loser gets the same answer as for a sequential duplicate.
                throw InteractionErrors.alreadyReported();
            }
            throw ex;
        }
    }
}
