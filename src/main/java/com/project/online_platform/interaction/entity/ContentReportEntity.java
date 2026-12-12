package com.project.online_platform.interaction.entity;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** A report of an inappropriate comment (FR-INT-06, UC-INT-03). */
@Entity
@Table(name = "content_reports", indexes = {
        @Index(name = "idx_content_reports_status_created", columnList = "status, created_at"),
        @Index(name = "idx_content_reports_comment", columnList = "comment_id"),
        @Index(name = "idx_content_reports_reporter", columnList = "reporter_id")
})
public class ContentReportEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "comment_id", nullable = false)
    private UUID commentId;

    @Column(name = "reporter_id", nullable = false)
    private UUID reporterId;

    @Column(name = "reason", nullable = false, length = 1000)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private ReportStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "resolved_by")
    private UUID resolvedBy;

    @Column(name = "resolution_note", length = 500)
    private String resolutionNote;

    /**
     * Optimistic-lock counter (migration V15). Hibernate adds {@code AND version = ?} to the UPDATE that decides a
     * report, so two administrators who loaded the same OPEN report cannot both write their decision: the second
     * UPDATE matches no row and fails. A wrapper type, so a new entity (null) is told apart from a stored one and
     * is inserted without a preliminary SELECT.
     * Go equivalent: {@code UPDATE ... WHERE id = ? AND version = ?} checked for zero rows affected.
     */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected ContentReportEntity() {
        // JPA
    }

    public static ContentReportEntity open(UUID commentId, UUID reporterId, String reason, Instant now) {
        ContentReportEntity report = new ContentReportEntity();
        report.id = UUID.randomUUID();
        report.commentId = Objects.requireNonNull(commentId);
        report.reporterId = Objects.requireNonNull(reporterId);
        report.reason = Objects.requireNonNull(reason);
        report.status = ReportStatus.OPEN;
        report.createdAt = now;
        return report;
    }

    public void resolve(ReportStatus status, UUID adminId, String note, Instant now) {
        this.status = Objects.requireNonNull(status);
        this.resolvedBy = adminId;
        this.resolutionNote = note;
        this.resolvedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCommentId() {
        return commentId;
    }

    public UUID getReporterId() {
        return reporterId;
    }

    public String getReason() {
        return reason;
    }

    public ReportStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public UUID getResolvedBy() {
        return resolvedBy;
    }

    public String getResolutionNote() {
        return resolutionNote;
    }
}
