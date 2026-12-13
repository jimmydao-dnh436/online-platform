package com.project.online_platform.shared.contract;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * What the Administration module needs from the Interaction module for UC-ADM-03 (FR-ADM-05).
 * Reports are created by FR-INT-06 (UC-INT-03).
 * <p>
 * <b>Implemented by the Interaction module (Tây, Minh).</b> Until a bean exists, the admin report
 * endpoints answer 503 FEATURE_NOT_READY.
 */
public interface ContentModeration {

    /** Reports with the given status (OPEN, RESOLVED, DISMISSED), oldest open report first. */
    Page<ContentReportView> findReports(String status, Pageable pageable);

    Optional<ContentReportView> findReport(UUID reportId);

    /** BR-INT-02: RESOLVED = the reported content is removed; DISMISSED = no violation, content stays. */
    ContentReportView resolve(UUID reportId, boolean removeContent, UUID adminId, String note);
}
