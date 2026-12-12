package com.project.online_platform.admin.service;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.admin.dto.ResolveReportRequest.Decision;
import com.project.online_platform.admin.exception.AdminErrors;
import com.project.online_platform.shared.contract.ContentModeration;
import com.project.online_platform.shared.contract.ContentReportView;

/** UC-ADM-03 Resolve reported content (FR-ADM-05, BR-INT-02). */
@Service
public class ReportModerationService {

    private static final Set<String> STATUSES = Set.of("OPEN", "RESOLVED", "DISMISSED");

    private final ObjectProvider<ContentModeration> moderation;
    private final AuditLogService auditLog;

    public ReportModerationService(ObjectProvider<ContentModeration> moderation, AuditLogService auditLog) {
        this.moderation = moderation;
        this.auditLog = auditLog;
    }

    /** Default: the OPEN reports, oldest first, so none waits forever. */
    @Transactional(readOnly = true)
    public Page<ContentReportView> list(String status, Pageable pageable) {
        String s = status == null || status.isBlank() ? "OPEN" : status.trim().toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(s)) {
            throw AdminErrors.invalidFilter("status", "must be OPEN, RESOLVED or DISMISSED");
        }
        return api().findReports(s, pageable);
    }

    @Transactional(readOnly = true)
    public ContentReportView get(UUID reportId) {
        return api().findReport(reportId).orElseThrow(AdminErrors::reportNotFound);
    }

    @Transactional
    public ContentReportView resolve(UUID adminId, UUID reportId, Decision decision, String note) {
        ContentModeration api = api();
        ContentReportView report = api.findReport(reportId).orElseThrow(AdminErrors::reportNotFound);
        if (!"OPEN".equals(report.status())) {
            throw AdminErrors.reportAlreadyResolved(report.status());
        }
        ContentReportView updated = api.resolve(reportId, decision == Decision.REMOVE_CONTENT, adminId, note);
        auditLog.record(adminId, decision == Decision.REMOVE_CONTENT ? "REPORT_RESOLVED" : "REPORT_DISMISSED",
                "REPORT", reportId, note,
                Map.of("commentId", String.valueOf(report.commentId()), "after", updated.status()));
        return updated;
    }

    private ContentModeration api() {
        ContentModeration api = moderation.getIfAvailable();
        if (api == null) {
            throw AdminErrors.featureNotReady("interaction");
        }
        return api;
    }
}
