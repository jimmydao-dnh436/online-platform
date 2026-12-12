package com.project.online_platform.user;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import com.project.online_platform.support.HttpPostgresTestBase;

/** Real chain: PUT /auth/me/password answers 429 RATE_LIMIT_EXCEEDED after five attempts of the same user. */
@AutoConfigureMockMvc
class ChangePasswordRateLimitPostgresTest extends HttpPostgresTestBase {

    private static final String BODY = "{\"currentPassword\":\"Wrong1!\",\"newPassword\":\"NewPass2@\"}";

    private org.springframework.test.web.servlet.ResultActions change(UUID user) throws Exception {
        return mvc.perform(put("/api/v1/auth/me/password").header(HttpHeaders.AUTHORIZATION, bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(BODY));
    }

    @Test
    void theSixthAttemptOfOneUserIsRefusedButAnotherUserIsNot() throws Exception {
        UUID user = seedUser();
        UUID other = seedUser();
        for (int attempt = 1; attempt <= 5; attempt++) {
            change(user).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        }

        change(user).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"));
        change(other).andExpect(status().isUnauthorized());
    }
}
