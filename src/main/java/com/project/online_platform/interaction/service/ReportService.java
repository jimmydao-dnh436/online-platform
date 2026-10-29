package com.project.online_platform.interaction.service;

import java.time.Clock;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.interaction.dto.request.ReportCommentRequest;
import com.project.online_platform.interaction.dto.response.ReportResponse;
import com.project.online_platform.interaction.entity.CommentEntity;
import com.project.online_platform.interaction.entity.ContentReportEntity;
import com.project.online_platform.interaction.entity.ReportStatus;
import com.project.online_platform.interaction.exception.InteractionErrors;
import com.project.online_platform.interaction.repository.CommentRepository;
import com.project.online_platform.interaction.repository.ContentReportRepository;

/** UC-INT-03: report inappropriate content (FR-INT-06). */
@Service
@Transactional
public class ReportService {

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

        ContentReportEntity report = reports.save(ContentReportEntity.open(commentId, userId,
                request.reason().trim(), clock.instant()));
        return ReportResponse.from(report);
    }
}
