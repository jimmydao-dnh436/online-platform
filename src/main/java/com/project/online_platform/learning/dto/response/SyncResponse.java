package com.project.online_platform.learning.dto.response;

import java.util.List;
import java.util.UUID;

/** Result of POST /api/v1/learning/sync: one result per operation, in the order sent (FR-OFF-10). */
public record SyncResponse(List<Result> results, List<ProgressResponse> progress) {

    /** Mapping to the device's operation states (SRS 9.5): APPLIED/DUPLICATE/IGNORED -> Synced, REJECTED -> Rejected. */
    public enum Status {
        APPLIED,
        DUPLICATE,
        IGNORED,
        REJECTED
    }

    /**
     * @param previousStatus only for DUPLICATE: the outcome stored the first time (APPLIED, IGNORED or REJECTED)
     * @param code           the error code when REJECTED (also repeated by a DUPLICATE of a rejected operation)
     */
    public record Result(UUID operationId, Status status, Status previousStatus, String code) {

        public Result(UUID operationId, Status status, String code) {
            this(operationId, status, null, code);
        }
    }
}
