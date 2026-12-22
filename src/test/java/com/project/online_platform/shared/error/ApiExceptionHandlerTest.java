package com.project.online_platform.shared.error;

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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.accessibility.controller.PreferenceController;
import com.project.online_platform.accessibility.service.PreferenceService;
import com.project.online_platform.assessment.controller.AssessmentAuthoringController;
import com.project.online_platform.assessment.repository.AssessmentQuestionRepository;
import com.project.online_platform.assessment.repository.AssessmentRepository;
import com.project.online_platform.assessment.service.AssessmentAccess;
import com.project.online_platform.assessment.service.AssessmentAuthoringService;
import com.project.online_platform.assessment.service.AssessmentDraftEditingService;
import com.project.online_platform.course.CourseApi;
import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.offline.controller.OfflineSyncController;
import com.project.online_platform.offline.service.OfflineGuardService;
import com.project.online_platform.shared.security.rbac.RbacTestPolicies;

@ExtendWith(MockitoExtension.class)
class ApiExceptionHandlerTest {

    @Mock
    private AssessmentRepository assessments;
    @Mock
    private AssessmentQuestionRepository questions;
    @Mock
    private OfflineGuardService offlineGuard;
    @Mock
    private PreferenceService preferences;
    @Mock
    private CourseApi courseApi;
    @Mock
    private LearningApi learningApi;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(
                        new AssessmentAuthoringController(
                                new AssessmentAuthoringService(
                                        assessments, questions, courseApi, learningApi, RbacTestPolicies.seededPolicy()),
                                new AssessmentDraftEditingService(assessments, questions,
                                        new AssessmentAccess(courseApi, learningApi, RbacTestPolicies.seededPolicy()))),
                        new OfflineSyncController(offlineGuard),
                        new PreferenceController(preferences),
                        new ProbeController())
                .setControllerAdvice(new ApiExceptionHandler())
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
        authenticateAs(UUID.randomUUID());
        when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.empty());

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
        authenticateAs(UUID.randomUUID());
        when(assessments.findByIdForUpdate(assessmentId))
                .thenThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint"));

        mvc.perform(post("/api/v1/assessments/{id}/publish", assessmentId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"))
                .andExpect(jsonPath("$.detail").value("The data was changed by another request, please retry"));
    }

    @Test
    void assessmentValidationErrorListsTheInvalidFields() throws Exception {
        authenticateAs(UUID.randomUUID());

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
        when(preferences.updatePreferences(any(), any()))
                .thenThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint"));

        mvc.perform(put("/api/v1/me/preferences")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fontScale\":125,\"theme\":\"DARK\",\"highContrast\":true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
    }


    // --- any other controller (for example the account module): the same shape ---

    @Test
    void businessErrorOfAnyControllerHasTheSameShape() throws Exception {
        mvc.perform(get("/test-only/api-exception"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Invalid credentials"))
                .andExpect(jsonPath("$.instance").value("/test-only/api-exception"))
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void malformedBodyOfAnyControllerHasTheSameDetail() throws Exception {
        mvc.perform(post("/test-only/body").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.detail").value("Malformed request body or parameter"))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    private static void authenticateAs(UUID userId) {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "HS256").subject(userId.toString()).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @RestController
    static class ProbeController {

        @GetMapping("/test-only/api-exception")
        String apiException() {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid credentials");
        }

        @PostMapping("/test-only/body")
        String body(@RequestBody Object body) {
            return "unreachable";
        }
    }
}
