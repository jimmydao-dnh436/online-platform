package com.project.online_platform.shared.contract;

import java.time.Instant;
import java.util.UUID;

/**
 * A report of inappropriate content as seen by an administrator (UC-ADM-03).
 *
 * @param status OPEN, RESOLVED or DISMISSED (BR-INT-02)
 */
public record ContentReportView(
        UUID id,
        UUID commentId,
        String commentExcerpt,
        UUID commentAuthorId,
        UUID courseId,
        UUID lessonId,
        UUID reporterId,
        String reason,
        String status,
        Instant createdAt,
        Instant resolvedAt) {
}
