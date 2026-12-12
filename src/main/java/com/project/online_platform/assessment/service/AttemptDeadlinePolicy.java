package com.project.online_platform.assessment.service;

import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.project.online_platform.assessment.model.AssessmentAttemptEntity;

/**
 * The one definition of "too late" for an attempt, shared by submit, autosave and the expiry job so that they can never
 * disagree: an attempt is accepted until its deadline plus a short grace (network latency, a slow device), and is
 * expired after that. An attempt without a deadline never expires.
 */
@Component
public class AttemptDeadlinePolicy {

    private final Duration grace;

    public AttemptDeadlinePolicy(@Value("${app.assessment.submit-grace-seconds:30}") long graceSeconds) {
        this.grace = Duration.ofSeconds(Math.max(graceSeconds, 0));
    }

    /** An attempt whose deadline is at or after the returned instant is still accepted at {@code now}. */
    public Instant cutoff(Instant now) {
        return now.minus(grace);
    }

    public boolean isExpired(AssessmentAttemptEntity attempt, Instant now) {
        return attempt.getDeadlineAt() != null && attempt.getDeadlineAt().isBefore(cutoff(now));
    }
}
