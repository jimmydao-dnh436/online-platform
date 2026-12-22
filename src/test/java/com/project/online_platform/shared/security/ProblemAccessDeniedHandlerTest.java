package com.project.online_platform.shared.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;

/**
 * The 403 written for a request refused by method security: status, media type and the machine-readable code are
 * the contract; the message of the exception (it names the failed expression) must never reach the client.
 */
class ProblemAccessDeniedHandlerTest {

    private final ProblemAccessDeniedHandler handler = new ProblemAccessDeniedHandler();

    @Test
    void writesAProblemDetailsBodyWithTheAccessDeniedCode() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.handle(new MockHttpServletRequest("POST", "/api/v1/categories/add"), response,
                new AccessDeniedException("Access Denied: hasAuthority('category:manage')"));

        String body = response.getContentAsString(StandardCharsets.UTF_8);
        assertEquals(403, response.getStatus());
        assertEquals("application/problem+json", response.getContentType());
        assertTrue(body.contains("\"code\":\"ACCESS_DENIED\""), body);
        assertTrue(body.contains("\"status\":403"), body);
        assertTrue(body.contains("\"title\":\"Forbidden\""), body);
        assertTrue(body.contains("\"type\":\"about:blank\""), body);
        assertFalse(body.contains("category:manage"), "the failed expression must not be echoed");
    }
}
