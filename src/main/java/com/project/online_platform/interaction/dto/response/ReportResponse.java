package com.project.online_platform.interaction.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.interaction.entity.ContentReportEntity;

public record ReportResponse(
        UUID id,
        UUID commentId,
        String reason,
        String status,
        Instant createdAt) {

    public static ReportResponse from(ContentReportEntity report) {
        return new ReportResponse(report.getId(), report.getCommentId(), report.getReason(),
                report.getStatus().name(), report.getCreatedAt());
    }
}
