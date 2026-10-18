package com.project.online_platform.learning.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Settings that follow open questions of the SRS, so the answer can change without touching code.
 *
 * @param sequentialUnlock         OQ-02: must a lesson be completed before the next one opens? Default false
 *                                 ("no locking; order is shown")
 * @param completionThresholdPercent BR-LRN-02: share of a video watched / document read that completes it (90)
 */
@Component
public record LearningSettings(
        @Value("${app.learning.sequential-unlock:false}") boolean sequentialUnlock,
        @Value("${app.learning.completion-threshold-percent:90}") int completionThresholdPercent) {
}
