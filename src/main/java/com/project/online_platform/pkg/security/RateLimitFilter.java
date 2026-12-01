package com.project.online_platform.pkg.security;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
 * Limits {@code POST /api/v1/auth/login} to {@value #CAPACITY} attempts per client IP per minute. Every call
 * uses one attempt, successful or not, so the limit also slows down password guessing.
 * <p>
 * The buckets live in this instance's memory: with several instances each one counts on its own, and the map
 * is not cleaned up, which is acceptable for the current single-instance deployment. The client address is the
 * socket address; {@code X-Forwarded-For} is deliberately not trusted because any client can forge it.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    static final int CAPACITY = 5;
    private static final String LOGIN_PATH = "/api/v1/auth/login";

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!isLoginAttempt(request)) {
            chain.doFilter(request, response);
            return;
        }

        String clientIp = request.getRemoteAddr();
        Bucket bucket = buckets.computeIfAbsent(clientIp, ip -> newBucket());
        if (bucket.tryConsume(1)) {
            chain.doFilter(request, response);
            return;
        }

        log.warn("Login rate limit exceeded for {}", clientIp);
        // ERROR 429 RATE_LIMIT_EXCEEDED: written here because the filter runs before the controller advice.
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("{\"status\":429,\"code\":\"RATE_LIMIT_EXCEEDED\","
                + "\"detail\":\"Too many login attempts. Try again in a minute.\"}");
    }

    private static boolean isLoginAttempt(HttpServletRequest request) {
        return "POST".equalsIgnoreCase(request.getMethod()) && request.getRequestURI().endsWith(LOGIN_PATH);
    }

    /** Full bucket of {@value #CAPACITY} attempts, refilled completely once a minute. */
    private static Bucket newBucket() {
        Bandwidth limit = Bandwidth.classic(CAPACITY, Refill.intervally(CAPACITY, Duration.ofMinutes(1)));
        return Bucket.builder().addLimit(limit).build();
    }
}
