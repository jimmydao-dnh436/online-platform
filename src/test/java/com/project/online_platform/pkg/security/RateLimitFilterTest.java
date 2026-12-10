package com.project.online_platform.pkg.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.ServletException;

/** The filter is a plain object, so it is tested with mock servlet objects and no Spring context. */
class RateLimitFilterTest {

    private static final String LOGIN = "/api/v1/auth/login";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-11-15T05:00:00Z"));
    private final RateLimitFilter filter = new RateLimitFilter(clock);

    private MockHttpServletResponse send(String method, String path, String clientIp)
            throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr(clientIp);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/auth/login",
            "/api/v1/auth/register",
            "/api/v1/auth/forgot-password",
            "/api/v1/auth/reset-password"
    })
    void allowsTheFirstFiveAttemptsAndRefusesTheSixthOnEverySensitiveRoute(String path) throws Exception {
        for (int attempt = 1; attempt <= RateLimitFilter.CAPACITY; attempt++) {
            assertThat(send("POST", path, "10.0.0.1").getStatus()).as("%s attempt %d", path, attempt).isEqualTo(200);
        }

        MockHttpServletResponse refused = send("POST", path, "10.0.0.1");

        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getContentAsString()).contains("RATE_LIMIT_EXCEEDED");
    }

    @Test
    void everyClientAddressAndEndpointHasItsOwnBucket() throws Exception {
        for (int attempt = 0; attempt < RateLimitFilter.CAPACITY; attempt++) {
            send("POST", LOGIN, "10.0.0.1");
        }

        assertThat(send("POST", LOGIN, "10.0.0.1").getStatus()).isEqualTo(429);
        assertThat(send("POST", LOGIN, "10.0.0.2").getStatus()).isEqualTo(200);
        assertThat(send("POST", "/api/v1/auth/forgot-password", "10.0.0.1").getStatus()).isEqualTo(200);
    }

    @Test
    void otherPathsAreNeverLimited() throws Exception {
        for (int attempt = 0; attempt < RateLimitFilter.CAPACITY + 3; attempt++) {
            assertThat(send("POST", "/api/v1/auth/refresh", "10.0.0.3").getStatus()).isEqualTo(200);
        }
    }

    @Test
    void onlyPostRequestsCount() throws Exception {
        for (int attempt = 0; attempt < RateLimitFilter.CAPACITY + 3; attempt++) {
            assertThat(send("GET", LOGIN, "10.0.0.4").getStatus()).isEqualTo(200);
        }
    }

    @Test
    void evictsIdleBucketsOnceTheyExpire() throws Exception {
        send("POST", LOGIN, "10.0.0.10");
        send("POST", LOGIN, "10.0.0.11");
        assertThat(filter.trackedBucketCount()).isEqualTo(2);

        clock.advance(RateLimitFilter.IDLE_TTL.plusSeconds(5));
        send("POST", LOGIN, "10.0.0.12");

        // The two stale buckets were swept and only the new client's bucket remains.
        assertThat(filter.trackedBucketCount()).isEqualTo(1);
    }

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> current;

        private MutableClock(Instant initial) {
            this.current = new AtomicReference<>(initial);
        }

        void advance(Duration delta) {
            current.updateAndGet(now -> now.plus(delta));
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current.get();
        }
    }
}
