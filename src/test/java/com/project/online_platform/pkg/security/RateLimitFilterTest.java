package com.project.online_platform.pkg.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.ServletException;

/** The filter is a plain object, so it is tested with mock servlet objects and no Spring context. */
class RateLimitFilterTest {

    private static final String LOGIN = "/api/v1/auth/login";

    private final RateLimitFilter filter = new RateLimitFilter();

    private MockHttpServletResponse send(String method, String path, String clientIp)
            throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr(clientIp);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void allowsTheFirstFiveLoginAttemptsAndRefusesTheSixth() throws Exception {
        for (int attempt = 1; attempt <= RateLimitFilter.CAPACITY; attempt++) {
            assertThat(send("POST", LOGIN, "10.0.0.1").getStatus()).as("attempt %d", attempt).isEqualTo(200);
        }

        MockHttpServletResponse refused = send("POST", LOGIN, "10.0.0.1");

        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getContentAsString()).contains("RATE_LIMIT_EXCEEDED");
    }

    @Test
    void everyClientAddressHasItsOwnLimit() throws Exception {
        for (int attempt = 0; attempt < RateLimitFilter.CAPACITY; attempt++) {
            send("POST", LOGIN, "10.0.0.1");
        }

        assertThat(send("POST", LOGIN, "10.0.0.1").getStatus()).isEqualTo(429);
        assertThat(send("POST", LOGIN, "10.0.0.2").getStatus()).isEqualTo(200);
    }

    @Test
    void otherPathsAreNeverLimited() throws Exception {
        for (int attempt = 0; attempt < RateLimitFilter.CAPACITY + 3; attempt++) {
            assertThat(send("POST", "/api/v1/auth/refresh", "10.0.0.3").getStatus()).isEqualTo(200);
        }
    }

    @Test
    void onlyPostRequestsToLoginCount() throws Exception {
        for (int attempt = 0; attempt < RateLimitFilter.CAPACITY + 3; attempt++) {
            assertThat(send("GET", LOGIN, "10.0.0.4").getStatus()).isEqualTo(200);
        }
    }
}
