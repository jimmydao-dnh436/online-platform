package com.project.online_platform.pkg.security;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Limits credential-sensitive POST endpoints ({@code /login}, {@code /register}, {@code /forgot-password},
 * {@code /reset-password}) to {@value #CAPACITY} attempts per client IP and endpoint per minute. Every call
 * consumes one attempt, successful or not, slowing down password guessing, account flooding and reset spam.
 * <p>
 * Buckets live in this instance's memory and are evicted once idle past {@link #IDLE_TTL}, so one-off client
 * addresses cannot grow the map without bound. The client address is {@code request.getRemoteAddr()};
 * {@code X-Forwarded-For} is deliberately not trusted unless a reverse proxy is explicitly configured in front.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    static final int CAPACITY = 5;
    static final Duration WINDOW = Duration.ofMinutes(1);
    /** A bucket untouched for longer than one full refill window holds full capacity again and is safe to drop. */
    static final Duration IDLE_TTL = Duration.ofMinutes(2);
    private static final Duration SWEEP_INTERVAL = Duration.ofMinutes(1);

    static final Set<String> LIMITED_POST_PATHS = Set.of(
            "/api/v1/auth/login",
            "/api/v1/auth/register",
            "/api/v1/auth/forgot-password",
            "/api/v1/auth/reset-password");

    private record BucketKey(String path, String clientIp) {
    }

    private static final class BucketEntry {
        private final Bucket bucket;
        private volatile Instant expiresAt;

        private BucketEntry(Bucket bucket, Instant expiresAt) {
            this.bucket = bucket;
            this.expiresAt = expiresAt;
        }
    }

    private final Clock clock;
    private final Map<BucketKey, BucketEntry> buckets = new ConcurrentHashMap<>();
    private final AtomicReference<Instant> nextSweepAt;

    public RateLimitFilter() {
        this(Clock.systemUTC());
    }

    @Autowired
    public RateLimitFilter(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.nextSweepAt = new AtomicReference<>(clock.instant().plus(SWEEP_INTERVAL));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = limitedPostPath(request);
        if (path == null) {
            chain.doFilter(request, response);
            return;
        }

        Instant now = clock.instant();
        evictExpiredIfDue(now);

        String clientIp = request.getRemoteAddr();
        BucketKey key = new BucketKey(path, clientIp);
        BucketEntry entry = buckets.compute(key, (k, existing) -> {
            if (existing == null || !existing.expiresAt.isAfter(now)) {
                return new BucketEntry(newBucket(), now.plus(IDLE_TTL));
            }
            existing.expiresAt = now.plus(IDLE_TTL);
            return existing;
        });

        if (entry.bucket.tryConsume(1)) {
            chain.doFilter(request, response);
            return;
        }

        log.warn("Auth rate limit exceeded on {} for {}", path, clientIp);
        // ERROR 429 RATE_LIMIT_EXCEEDED: written here because the filter runs before the controller advice.
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"Too Many Requests\",\"status\":429,"
                + "\"code\":\"RATE_LIMIT_EXCEEDED\","
                + "\"detail\":\"Too many attempts. Try again in a minute.\"}");
    }

    /** Package-visible for unit tests verifying idle-bucket cleanup. */
    int trackedBucketCount() {
        return buckets.size();
    }

    private void evictExpiredIfDue(Instant now) {
        Instant scheduled = nextSweepAt.get();
        if (!now.isBefore(scheduled) && nextSweepAt.compareAndSet(scheduled, now.plus(SWEEP_INTERVAL))) {
            buckets.entrySet().removeIf(e -> !e.getValue().expiresAt.isAfter(now));
        }
    }

    private static String limitedPostPath(HttpServletRequest request) {
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return null;
        }
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return LIMITED_POST_PATHS.contains(path) ? path : null;
    }

    /** Full bucket of {@value #CAPACITY} attempts, refilled completely once per {@link #WINDOW}. */
    private static Bucket newBucket() {
        Bandwidth limit = Bandwidth.classic(CAPACITY, Refill.intervally(CAPACITY, WINDOW));
        return Bucket.builder().addLimit(limit).build();
    }
}
