package com.project.online_platform.shared.error;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.accessibility.controller.PreferenceController;
import com.project.online_platform.accessibility.service.PreferenceService;
import com.project.online_platform.assessment.controller.AssessmentAuthoringController;
import com.project.online_platform.assessment.repository.AssessmentQuestionRepository;
import com.project.online_platform.assessment.repository.AssessmentRepository;
import com.project.online_platform.assessment.service.AssessmentAuthoringService;
import com.project.online_platform.offline.controller.OfflineSyncController;
import com.project.online_platform.offline.service.OfflineGuardService;
import com.project.online_platform.pkg.exception.GlobalExceptionHandler;

/**
 * Checks which error advice answers for which controller package, using the real controllers (and the real
 * assessment service) in a standalone MockMvc. Both advices are registered, as in the application, so the
 * tests also show that the unscoped {@link GlobalExceptionHandler} does not compete with the scoped
 * {@link ApiExceptionHandler} (in Go terms: two error middlewares, the narrower one wins by order).
 * <p>
 * The signal that the scoped advice answered is a handler the pkg advice does not have: a shared
 * {@link ApiException} and {@link DataIntegrityViolationException} are only mapped by {@link ApiExceptionHandler}.
 */
@ExtendWith(MockitoExtension.class)
class ApiExceptionHandlerScopeTest {

    @Mock
    private AssessmentRepository assessments;
    @Mock
    private AssessmentQuestionRepository questions;
    @Mock
    private OfflineGuardService offlineGuard;
    @Mock
    private PreferenceService preferences;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(
                        new AssessmentAuthoringController(new AssessmentAuthoringService(assessments, questions)),
                        new OfflineSyncController(offlineGuard),
                        new PreferenceController(preferences),
                        new OutOfScopeController())
                // Same two advices the application has; their relative order comes from @Order, not from this list.
                .setControllerAdvice(new GlobalExceptionHandler(), new ApiExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    // --- assessment package ---

    @Test
    void assessmentBusinessErrorIsProblemDetailsWithCode() throws Exception {
        UUID assessmentId = UUID.randomUUID();
        when(assessments.findById(assessmentId)).thenReturn(Optional.empty());

        // The real service throws the shared ApiException: 404, code and message are unchanged.
        mvc.perform(post("/api/v1/assessments/{id}/publish", assessmentId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Assessment not found"))
                .andExpect(jsonPath("$.instance").value("/api/v1/assessments/" + assessmentId + "/publish"))
                .andExpect(jsonPath("$.code").value("ASSESSMENT_NOT_FOUND"));
    }

    @Test
    void assessmentDataIntegrityViolationIsConflictConcurrentUpdate() throws Exception {
        UUID assessmentId = UUID.randomUUID();
        when(assessments.findById(assessmentId))
                .thenThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint"));

        mvc.perform(post("/api/v1/assessments/{id}/publish", assessmentId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"))
                // The driver message must not leak to the client.
                .andExpect(jsonPath("$.detail").value("The data was changed by another request, please retry"));
    }

    @Test
    void assessmentValidationErrorListsTheInvalidFields() throws Exception {
        mvc.perform(post("/api/v1/assessments/{id}/questions", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionOrder\":1,\"questionType\":\"ESSAY\",\"content\":\"\",\"points\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.content").exists());

        verifyNoInteractions(assessments);
    }

    // --- offline package ---

    @Test
    void offlineBusinessErrorIsProblemDetailsWithCode() throws Exception {
        authenticateAs(UUID.randomUUID());
        UUID assessmentId = UUID.randomUUID();
        when(offlineGuard.getPracticePackage(any(), any())).thenThrow(new ApiException(HttpStatus.FORBIDDEN,
                "OFFLINE_GRADED_DOWNLOAD_FORBIDDEN", "Only PRACTICE assessments can be downloaded for offline use"));

        mvc.perform(get("/api/v1/offline/practice-packages/{id}", assessmentId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OFFLINE_GRADED_DOWNLOAD_FORBIDDEN"))
                .andExpect(jsonPath("$.detail").value("Only PRACTICE assessments can be downloaded for offline use"));
    }

    @Test
    void offlineMalformedPathIdIsValidationError() throws Exception {
        authenticateAs(UUID.randomUUID());

        // Only the scoped advice maps a path variable that is not a UUID to 400 VALIDATION_ERROR.
        mvc.perform(get("/api/v1/offline/practice-packages/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(offlineGuard);
    }

    // --- accessibility package ---

    @Test
    void accessibilityDataIntegrityViolationIsConflictConcurrentUpdate() throws Exception {
        UUID userId = UUID.randomUUID();
        authenticateAs(userId);
        // Two first-time saves of the same user's preferences race on the primary key.
        when(preferences.updatePreferences(any(), any()))
                .thenThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint"));

        mvc.perform(put("/api/v1/me/preferences")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fontScale\":125,\"theme\":\"DARK\",\"highContrast\":true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
    }

    // --- outside the scope: the pkg advice stays in charge ---

    @Test
    void controllerOutsideTheScopeStillUsesThePkgHandlerForItsOwnApiException() throws Exception {
        mvc.perform(get("/test-only/pkg-api-exception"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.detail").value("Invalid credentials"));
    }

    @Test
    void controllerOutsideTheScopeIsNotMappedByTheScopedAdvice() throws Exception {
        // The scoped advice must not leak into other modules: a shared.error.ApiException thrown outside the
        // scoped packages is not handled by GlobalExceptionHandler, so MockMvc rethrows it.
        assertThatThrownBy(() -> mvc.perform(get("/test-only/shared-api-exception")))
                .hasRootCauseInstanceOf(ApiException.class);
        // Meanwhile, DataIntegrityViolationException outside the scope is now mapped to 409 CONCURRENT_UPDATE
        // by GlobalExceptionHandler (unified in P3b).
        mvc.perform(get("/test-only/data-integrity"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
    }

    private static void authenticateAs(UUID userId) {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "HS256").subject(userId.toString()).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    /**
     * Stands in for a controller of the {@code user} module: this class lives in
     * {@code com.project.online_platform.shared.error}, which is not one of the scoped packages.
     */
    @RestController
    static class OutOfScopeController {

        @GetMapping("/test-only/pkg-api-exception")
        String pkgApiException() {
            throw new com.project.online_platform.pkg.exception.ApiException(HttpStatus.UNAUTHORIZED,
                    "INVALID_CREDENTIALS", "Invalid credentials");
        }

        @GetMapping("/test-only/data-integrity")
        String dataIntegrity() {
            throw new DataIntegrityViolationException("duplicate key");
        }

        @GetMapping("/test-only/shared-api-exception")
        String sharedApiException() {
            throw new ApiException(HttpStatus.FORBIDDEN, "SCOPED_ONLY", "Only scoped advice handles shared ApiException");
        }
    }
}
