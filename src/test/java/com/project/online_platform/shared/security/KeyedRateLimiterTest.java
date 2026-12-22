package com.project.online_platform.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

class KeyedRateLimiterTest {

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-01T00:00:00Z"));
    private final Clock clock = new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    };
    private final KeyedRateLimiter<String> limiter =
            new KeyedRateLimiter<>(2, Duration.ofMinutes(1), Duration.ofMinutes(2), clock);

    @Test
    void refusesOnceTheKeyHasUsedItsAttemptsAndRefillsAfterTheWindow() {
        assertThat(limiter.tryAcquire("a")).isTrue();
        assertThat(limiter.tryAcquire("a")).isTrue();
        assertThat(limiter.tryAcquire("a")).isFalse();
        assertThat(limiter.tryAcquire("b")).as("another key has its own bucket").isTrue();

        now.updateAndGet(t -> t.plus(Duration.ofMinutes(1)).plusSeconds(1));

        assertThat(limiter.tryAcquire("a")).isTrue();
    }

    @Test
    void dropsBucketsThatWereIdleLongerThanTheTtl() {
        limiter.tryAcquire("a");
        limiter.tryAcquire("b");
        assertThat(limiter.trackedCount()).isEqualTo(2);

        now.updateAndGet(t -> t.plus(Duration.ofMinutes(3)));
        limiter.tryAcquire("c");

        assertThat(limiter.trackedCount()).isEqualTo(1);
    }
}
