package com.project.online_platform.shared.security;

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

    private MockHttpServletResponse sendJson(String path, String clientIp, String json, MockFilterChain chain)
            throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setRemoteAddr(clientIp);
        request.setContentType("application/json");
        request.setContent(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        return response;
    }

    private MockHttpServletResponse login(String clientIp, String identifier) throws Exception {
        return sendJson(LOGIN, clientIp, "{\"identifier\":\"" + identifier + "\",\"password\":\"pw\"}",
                new MockFilterChain());
    }

    @Test
    void classmatesBehindOneAddressEachKeepTheirOwnFiveAttempts() throws Exception {
        // 12 students x 5 attempts stays under the per-address ceiling of 60.
        for (int student = 0; student < 12; student++) {
            for (int attempt = 0; attempt < RateLimitFilter.CAPACITY; attempt++) {
                assertThat(login("10.1.0.1", "student" + student).getStatus())
                        .as("student %d attempt %d", student, attempt).isEqualTo(200);
            }
        }
    }

    @Test
    void oneIdentityIsStillRefusedOnTheSixthAttemptFromTheSameAddress() throws Exception {
        for (int attempt = 0; attempt < RateLimitFilter.CAPACITY; attempt++) {
            login("10.1.0.2", "victim");
        }

        MockHttpServletResponse refused = login("10.1.0.2", "victim");

        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getContentAsString()).contains("RATE_LIMIT_EXCEEDED");
        // Another account at the same address, and the same account from another address, are not affected.
        assertThat(login("10.1.0.2", "someone-else").getStatus()).isEqualTo(200);
        assertThat(login("10.1.0.3", "victim").getStatus()).isEqualTo(200);
    }

    @Test
    void caseAndSurroundingSpacesDoNotCreateANewBucket() throws Exception {
        for (int attempt = 0; attempt < RateLimitFilter.CAPACITY; attempt++) {
            login("10.1.0.4", attempt % 2 == 0 ? "Ada@Example.com" : "  ada@example.COM ");
        }

        assertThat(login("10.1.0.4", "ada@example.com").getStatus()).isEqualTo(429);
    }

    @Test
    void rotatingIdentitiesFromOneAddressStopsAtTheAddressCeiling() throws Exception {
        for (int identity = 0; identity < RateLimitFilter.IP_CEILING; identity++) {
            assertThat(login("10.1.0.5", "bot" + identity).getStatus()).isEqualTo(200);
        }

        assertThat(login("10.1.0.5", "bot-one-more").getStatus()).isEqualTo(429);
        assertThat(login("10.1.0.6", "bot-one-more").getStatus()).isEqualTo(200);
    }

    @Test
    void registerAndForgotPasswordUseTheEmailAsIdentity() throws Exception {
        for (String path : new String[] { "/api/v1/auth/register", "/api/v1/auth/forgot-password" }) {
            for (int attempt = 0; attempt < RateLimitFilter.CAPACITY; attempt++) {
                sendJson(path, "10.1.0.7", "{\"email\":\"a@example.com\",\"username\":\"u" + attempt + "\"}",
                        new MockFilterChain());
            }

            assertThat(sendJson(path, "10.1.0.7", "{\"email\":\"a@example.com\"}", new MockFilterChain())
                    .getStatus()).as(path).isEqualTo(429);
            assertThat(sendJson(path, "10.1.0.7", "{\"email\":\"b@example.com\"}", new MockFilterChain())
                    .getStatus()).as(path).isEqualTo(200);
        }
    }

    /** These endpoints read {@code email}, so an extra random {@code identifier} must not open a new bucket. */
    @Test
    void anExtraIdentifierDoesNotBypassTheLimitOfAnEmail() throws Exception {
        for (String path : new String[] { "/api/v1/auth/register", "/api/v1/auth/forgot-password" }) {
            for (int attempt = 0; attempt < RateLimitFilter.CAPACITY; attempt++) {
                sendJson(path, "10.1.0.9", "{\"identifier\":\"random" + attempt + "\",\"email\":\"a@example.com\"}",
                        new MockFilterChain());
            }

            assertThat(sendJson(path, "10.1.0.9", "{\"identifier\":\"one-more\",\"email\":\"a@example.com\"}",
                    new MockFilterChain()).getStatus()).as(path).isEqualTo(429);
        }
    }

    @Test
    void anEncodedPathCountsInTheSameBucketAsThePlainOne() throws Exception {
        for (int attempt = 0; attempt < RateLimitFilter.CAPACITY; attempt++) {
            send("POST", LOGIN, "10.0.0.20");
        }

        assertThat(send("POST", "/api/v1/auth/%6Cogin", "10.0.0.20").getStatus()).isEqualTo(429);
    }

    @Test
    void aBodyWithoutIdentityFallsBackToFiveAttemptsPerAddress() throws Exception {
        for (String body : new String[] { "{not json", "{}", "[1,2]", "{\"identifier\":42}" }) {
            String ip = "10.2." + Math.abs(body.hashCode() % 200) + ".1";
            for (int attempt = 0; attempt < RateLimitFilter.CAPACITY; attempt++) {
                sendJson(LOGIN, ip, body, new MockFilterChain());
            }

            assertThat(sendJson(LOGIN, ip, body, new MockFilterChain()).getStatus()).as(body).isEqualTo(429);
        }
    }

    @Test
    void theControllerCanStillReadTheBodyAfterTheFilterLookedAtIt() throws Exception {
        String json = "{\"identifier\":\"ada\",\"password\":\"pw\"}";
        AtomicReference<String> seen = new AtomicReference<>();
        MockFilterChain chain = new MockFilterChain(new jakarta.servlet.http.HttpServlet() {
            @Override
            protected void doPost(jakarta.servlet.http.HttpServletRequest req, jakarta.servlet.http.HttpServletResponse res)
                    throws IOException {
                seen.set(new String(req.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            }
        });

        sendJson(LOGIN, "10.1.0.8", json, chain);

        assertThat(seen.get()).isEqualTo(json);
    }

    @Test
    void evictsIdleIpBucketsAndIdentityBucketsTogether() throws Exception {
        login("10.1.1.1", "one");
        login("10.1.1.2", "two");
        assertThat(filter.trackedIpCount()).isEqualTo(2);

        clock.advance(RateLimitFilter.IDLE_TTL.plusSeconds(5));
        login("10.1.1.3", "three");

        assertThat(filter.trackedIpCount()).isEqualTo(1);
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
