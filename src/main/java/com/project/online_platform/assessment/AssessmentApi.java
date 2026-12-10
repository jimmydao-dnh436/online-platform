package com.project.online_platform.assessment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Public API of the Assessment module exposed to other modules (CON-10).
 */
public interface AssessmentApi {

    PracticePackageView getPracticePackage(UUID studentId, UUID assessmentId);

    OfflinePracticeOutcome recordOfflinePractice(
            UUID studentId,
            UUID assessmentId,
            UUID localAttemptId,
            BigDecimal score,
            Instant startedAt,
            Instant completedAt);
}