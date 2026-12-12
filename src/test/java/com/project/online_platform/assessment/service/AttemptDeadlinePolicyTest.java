package com.project.online_platform.assessment.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.project.online_platform.assessment.model.AssessmentAttemptEntity;

class AttemptDeadlinePolicyTest {

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");

    @ParameterizedTest(name = "deadline {0}s ago with grace {1}s is expired: {2}")
    @CsvSource({
            "-60, 30, false",   // deadline still in the future
            "0, 30, false",     // exactly at the deadline
            "30, 30, false",    // exactly at the end of the grace period: still accepted
            "31, 30, true",     // one second beyond the grace period
            "5, 0, true",       // no grace configured: any lateness expires
            "0, 0, false" })
    void anAttemptExpiresOnlyAfterItsDeadlinePlusGrace(long secondsAgo, long graceSeconds, boolean expired) {
        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setDeadlineAt(NOW.minusSeconds(secondsAgo));

        assertThat(new AttemptDeadlinePolicy(graceSeconds).isExpired(attempt, NOW)).isEqualTo(expired);
    }

    @org.junit.jupiter.api.Test
    void anAttemptWithoutADeadlineNeverExpires() {
        assertThat(new AttemptDeadlinePolicy(30).isExpired(new AssessmentAttemptEntity(), NOW)).isFalse();
    }
}
