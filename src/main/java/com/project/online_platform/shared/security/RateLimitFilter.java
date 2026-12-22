package com.project.online_platform.shared.security;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Limits credential-sensitive POST endpoints ({@code /login}, {@code /register}, {@code /forgot-password},
 * {@code /reset-password}). Every call consumes attempts, successful or not, slowing down password guessing, account
 * flooding and reset spam. Two buckets must both have room:
 * <ul>
 *   <li>per (endpoint, client IP, account identity): {@value #CAPACITY} attempts a minute, where the identity is the
 *       normalised {@code identifier}/{@code email}/{@code username} of the JSON body. One account cannot be hammered
 *       from one address, yet a whole classroom behind one NAT address can each sign in with their own account;</li>
 *   <li>per (endpoint, client IP): {@value #IP_CEILING} attempts a minute, so rotating identities from one address
 *       does not make scanning free.</li>
 * </ul>
 * A request without a usable identity (reset-password, malformed or oversized body, no declared length) falls back to
 * the identity "" and so to the original {@value #CAPACITY}-per-IP rule: the failure direction is always stricter.
 * <p>
 * Buckets live in this instance's memory and are evicted once idle past {@link #IDLE_TTL}. The client address is
 * {@code request.getRemoteAddr()}; {@code X-Forwarded-For} is deliberately not trusted unless a reverse proxy is
 * explicitly configured in front.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    static final int CAPACITY = 5;
    static final int IP_CEILING = 60;
    static final Duration WINDOW = Duration.ofMinutes(1);
    /** A bucket untouched for longer than one full refill window holds full capacity again and is safe to drop. */
    static final Duration IDLE_TTL = Duration.ofMinutes(2);

    static final Set<String> LIMITED_POST_PATHS = Set.of(
            "/api/v1/auth/login",
            "/api/v1/auth/register",
            "/api/v1/auth/forgot-password",
            "/api/v1/auth/reset-password");

    /** Endpoints whose body names the account the attempt is about. */
    private static final Set<String> IDENTITY_PATHS = Set.of(
            "/api/v1/auth/login",
            "/api/v1/auth/register",
            "/api/v1/auth/forgot-password");

    private record IpKey(String path, String clientIp) {
    }

    private record IdentityKey(String path, String clientIp, String identity) {
    }

    private final KeyedRateLimiter<IdentityKey> perIdentity;
    private final KeyedRateLimiter<IpKey> perIp;

    public RateLimitFilter() {
        this(Clock.systemUTC());
    }

    @Autowired
    public RateLimitFilter(Clock clock) {
        Objects.requireNonNull(clock, "clock");
        this.perIdentity = new KeyedRateLimiter<>(CAPACITY, WINDOW, IDLE_TTL, clock);
        this.perIp = new KeyedRateLimiter<>(IP_CEILING, WINDOW, IDLE_TTL, clock);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = limitedPostPath(request);
        if (path == null) {
            chain.doFilter(request, response);
            return;
        }

        String clientIp = request.getRemoteAddr();
        HttpServletRequest forwarded = request;
        String identity = "";
        if (IDENTITY_PATHS.contains(path)) {
            Optional<AuthBody> buffered = AuthBody.buffer(request);
            if (buffered.isPresent()) {
                forwarded = buffered.get();
                identity = buffered.get().identity().orElse("");
            }
        }

        // The IP bucket goes first: a refused scan must not create identity buckets (memory) for its guesses.
        if (perIp.tryAcquire(new IpKey(path, clientIp)) && perIdentity.tryAcquire(new IdentityKey(path, clientIp, identity))) {
            chain.doFilter(forwarded, response);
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
        return perIdentity.trackedCount();
    }

    /** Package-visible for unit tests verifying that the per-IP buckets are cleaned up as well. */
    int trackedIpCount() {
        return perIp.trackedCount();
    }

    private static String limitedPostPath(HttpServletRequest request) {
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return null;
        }
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return LIMITED_POST_PATHS.contains(path) ? path : null;
    }
}
