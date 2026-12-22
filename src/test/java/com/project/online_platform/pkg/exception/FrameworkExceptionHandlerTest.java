package com.project.online_platform.pkg.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.constraints.Positive;

import com.project.online_platform.shared.error.ApiExceptionHandler;

/**
 * Errors raised by Spring MVC itself (no handler, wrong method, wrong media type, missing parameter) must carry
 * the same Problem Details shape and a stable {@code code} as errors raised by our own services.
 * The three advices are registered together, exactly as in the application, so this also proves that the
 * framework advice does not change the codes the two existing advices already return.
 */
class FrameworkExceptionHandlerTest {

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new ProbeController())
                .setControllerAdvice(new GlobalExceptionHandler(), new ApiExceptionHandler(),
                        new FrameworkExceptionHandler())
                .build();
    }

    @Test
    void unknownRouteIsNotFoundWithCode() throws Exception {
        mvc.perform(get("/probe/unknown"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.instance").value("/probe/unknown"));
    }

    @Test
    void wrongMethodIsMethodNotAllowedWithCode() throws Exception {
        mvc.perform(delete("/probe/echo"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
                .andExpect(jsonPath("$.instance").value("/probe/echo"));
    }

    @Test
    void unsupportedContentTypeIsUnsupportedMediaTypeWithCode() throws Exception {
        mvc.perform(post("/probe/echo").contentType(MediaType.TEXT_PLAIN).content("hello"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.status").value(415))
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    void missingRequiredParameterIsBadRequestWithCode() throws Exception {
        mvc.perform(get("/probe/required"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("MISSING_PARAMETER"))
                .andExpect(jsonPath("$.instance").value("/probe/required"));
    }

    // Already mapped by the two existing advices; the framework advice must leave these codes untouched.
    @Test
    void malformedJsonKeepsItsExistingValidationErrorCode() throws Exception {
        mvc.perform(post("/probe/echo").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void wrongParameterTypeKeepsItsExistingValidationErrorCode() throws Exception {
        mvc.perform(get("/probe/item/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    // A constraint on a single controller parameter raises HandlerMethodValidationException (Spring 6.1+).
    @Test
    void failedConstraintOnARequestParameterIsValidationErrorWithCodeAndErrorsMap() throws Exception {
        mvc.perform(get("/probe/page").param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.instance").value("/probe/page"))
                .andExpect(jsonPath("$.errors.size").value("must be greater than 0"));
    }

    @Test
    void aParameterThatSatisfiesItsConstraintIsStillAccepted() throws Exception {
        mvc.perform(get("/probe/page").param("size", "5"))
                .andExpect(status().isOk());
    }

    @RestController
    static class ProbeController {

        @GetMapping("/probe/page")
        String page(@RequestParam("size") @Positive int size) {
            return "size " + size;
        }

        @PostMapping(value = "/probe/echo", consumes = MediaType.APPLICATION_JSON_VALUE)
        String echo(@RequestBody java.util.Map<String, String> body) {
            return "ok";
        }

        @GetMapping("/probe/required")
        String required(@RequestParam("q") String q) {
            return q;
        }

        @GetMapping("/probe/item/{id}")
        String item(@PathVariable UUID id) {
            return id.toString();
        }
    }
}
