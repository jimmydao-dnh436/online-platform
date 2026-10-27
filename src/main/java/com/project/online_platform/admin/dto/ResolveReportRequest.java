package com.project.online_platform.admin.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of POST /api/v1/admin/reports/{reportId}/resolution (FR-ADM-05, BR-INT-02). */
public record ResolveReportRequest(@NotNull Decision decision, @Size(max = 500) String note) {

    public enum Decision {
        /** Violation: the content is removed, the report becomes RESOLVED. */
        REMOVE_CONTENT,
        /** No violation: the content stays, the report becomes DISMISSED. */
        DISMISS
    }
}
