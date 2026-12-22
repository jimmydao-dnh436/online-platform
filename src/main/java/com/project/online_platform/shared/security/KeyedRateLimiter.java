package com.project.online_platform.shared.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import io.github.bucket4j.TimeMeter;

/**
 * In-memory token-bucket limiter with one bucket per key: {@code capacity} attempts per {@code window}, refilled
 * completely once per window. Shared by the login-style filter (keys: IP, or IP and identity) and by the password
 * change use case (key: user id). Go equivalent: a {@code map[key]*rate.Limiter} behind a mutex with a janitor.
 * <p>
 * A bucket idle for longer than one full window holds its full capacity again, so it is dropped after
 * {@code idleTtl}; a sweep runs at most once a minute, so keys controlled by a client cannot grow the map for ever.
 * State is per instance (no shared store), like the original filter.
 */
public final class KeyedRateLimiter<K> {

    private static final Duration SWEEP_INTERVAL = Duration.ofMinutes(1);

    private static final class Entry {
        private final Bucket bucket;
        private volatile Instant expiresAt;

        private Entry(Bucket bucket, Instant expiresAt) {
            this.bucket = bucket;
            this.expiresAt = expiresAt;
        }
    }

    private final int capacity;
    private final Duration window;
    private final Duration idleTtl;
    private final Clock clock;
    private final Map<K, Entry> buckets = new ConcurrentHashMap<>();
    private final AtomicReference<Instant> nextSweepAt;

    public KeyedRateLimiter(int capacity, Duration window, Duration idleTtl, Clock clock) {
        this.capacity = capacity;
        this.window = window;
        this.idleTtl = idleTtl;
        this.clock = Objects.requireNonNull(clock, "clock");
        this.nextSweepAt = new AtomicReference<>(clock.instant().plus(SWEEP_INTERVAL));
    }

    /** Consumes one attempt of the key's bucket; false when the key has used up its attempts in this window. */
    public boolean tryAcquire(K key) {
        Instant now = clock.instant();
        sweepIfDue(now);
        Entry entry = buckets.compute(key, (k, existing) -> {
            if (existing == null || !existing.expiresAt.isAfter(now)) {
                return new Entry(newBucket(), now.plus(idleTtl));
            }
            existing.expiresAt = now.plus(idleTtl);
            return existing;
        });
        return entry.bucket.tryConsume(1);
    }

    /** Number of buckets currently held; for tests of the clean-up. */
    public int trackedCount() {
        return buckets.size();
    }

    private void sweepIfDue(Instant now) {
        Instant scheduled = nextSweepAt.get();
        if (!now.isBefore(scheduled) && nextSweepAt.compareAndSet(scheduled, now.plus(SWEEP_INTERVAL))) {
            buckets.entrySet().removeIf(e -> !e.getValue().expiresAt.isAfter(now));
        }
    }

    /**
     * The bucket reads time from the same clock as the idle sweep, not from the system timer. With the default
     * system clock nothing changes; with a fixed or manual clock the refill is deterministic in tests.
     */
    private Bucket newBucket() {
        TimeMeter meter = new TimeMeter() {
            @Override
            public long currentTimeNanos() {
                return ChronoUnit.NANOS.between(Instant.EPOCH, clock.instant());
            }

            @Override
            public boolean isWallClockBased() {
                return true;
            }
        };
        return Bucket.builder().withCustomTimePrecision(meter)
                .addLimit(Bandwidth.classic(capacity, Refill.intervally(capacity, window))).build();
    }
}
