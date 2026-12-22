package com.project.online_platform.shared.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import com.project.online_platform.support.HttpPostgresTestBase;

/** Hostile request shapes through the real security chain: encoded auth paths and huge page numbers. */
@AutoConfigureMockMvc
class RequestBoundsPostgresTest extends HttpPostgresTestBase {

    /** Spring routes {@code %6C} as {@code l}, so the limiter has to see the same path. */
    @Test
    void aPercentEncodedLoginPathIsStillRateLimited() throws Exception {
        String body = "{\"identifier\":\"nobody-" + UUID.randomUUID() + "\",\"password\":\"Wrong1!pass\"}";
        URI encoded = URI.create("/api/v1/auth/%6Cogin");

        for (int attempt = 1; attempt <= RateLimitFilter.CAPACITY; attempt++) {
            mvc.perform(post(encoded).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isUnauthorized());
        }

        mvc.perform(post(encoded).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"));
    }

    @Test
    void aHugePageNumberIsAnEmptyPageNotAServerError() throws Exception {
        UUID admin = seedUser();
        String bearer = "Bearer " + jwtUtils.generateAccessToken(admin, "someone@example.test", List.of("ADMIN"), 0);
        String huge = String.valueOf(Integer.MAX_VALUE);

        // Pages.of (administration) and the course module's own paging (public catalog).
        mvc.perform(get("/api/v1/admin/users").param("page", huge).param("size", "50")
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());
        mvc.perform(get("/api/v1/courses").param("page", huge).param("size", "50"))
                .andExpect(status().isOk());
    }
}
