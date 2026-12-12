package com.project.online_platform.pkg.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import com.project.online_platform.support.HttpPostgresTestBase;

/**
 * The same framework errors through the real application: real security chain, real handler mappings and the
 * real {@code /**} resource handler (which is what produces NoResourceFoundException for an unknown path).
 */
@AutoConfigureMockMvc
class FrameworkErrorsPostgresTest extends HttpPostgresTestBase {

    @Test
    void unknownApiPathReturnsNotFoundWithCode() throws Exception {
        UUID user = seedUser();

        mvc.perform(get("/api/v1/does-not-exist").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.instance").value("/api/v1/does-not-exist"));
    }

    @Test
    void unsupportedMethodReturnsMethodNotAllowedWithCode() throws Exception {
        UUID user = seedUser();

        // /me/preferences only accepts GET and PUT.
        mvc.perform(delete("/api/v1/me/preferences").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void unsupportedContentTypeReturnsUnsupportedMediaTypeWithCode() throws Exception {
        UUID user = seedUser();

        mvc.perform(put("/api/v1/me/preferences").header(HttpHeaders.AUTHORIZATION, bearer(user))
                        .contentType(MediaType.TEXT_PLAIN).content("fontScale=125"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }
}
