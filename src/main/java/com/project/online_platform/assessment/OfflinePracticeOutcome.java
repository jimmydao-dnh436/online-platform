package com.project.online_platform.assessment;

import java.util.UUID;

public record OfflinePracticeOutcome(
        UUID attemptId,
        boolean duplicate,
        String rejectionCode,
        String rejectionReason) {

    public static OfflinePracticeOutcome applied(UUID attemptId) {
        return new OfflinePracticeOutcome(attemptId, false, null, null);
    }

    public static OfflinePracticeOutcome duplicate(UUID attemptId) {
        return new OfflinePracticeOutcome(attemptId, true, null, null);
    }

    public static OfflinePracticeOutcome rejected(String code, String reason) {
        return new OfflinePracticeOutcome(null, false, code, reason);
    }
}