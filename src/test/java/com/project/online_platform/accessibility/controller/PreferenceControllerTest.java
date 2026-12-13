package com.project.online_platform.accessibility.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.project.online_platform.accessibility.dto.PreferenceResponse;
import com.project.online_platform.accessibility.dto.UpdatePreferenceRequest;
import com.project.online_platform.accessibility.model.ThemeMode;
import com.project.online_platform.accessibility.service.PreferenceService;
import com.project.online_platform.pkg.exception.GlobalExceptionHandler;

@ExtendWith(MockitoExtension.class)
class PreferenceControllerTest {

    @Mock
    private PreferenceService preferenceService;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new PreferenceController(preferenceService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void getPreferencesReturns200WithCurrentSettings() throws Exception {
        UUID userId = UUID.randomUUID();
        authenticateAs(userId);
        when(preferenceService.getPreferences(userId)).thenReturn(
                new PreferenceResponse(100, ThemeMode.LIGHT, false, 1, Instant.parse("2026-12-02T15:00:00Z")));

        mvc.perform(get("/api/v1/me/preferences"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fontScale").value(100))
                .andExpect(jsonPath("$.theme").value("LIGHT"))
                .andExpect(jsonPath("$.highContrast").value(false))
                .andExpect(jsonPath("$.revision").value(1));
    }

    @Test
    void updatePreferencesReturns200WhenValid() throws Exception {
        UUID userId = UUID.randomUUID();
        authenticateAs(userId);
        UpdatePreferenceRequest req = new UpdatePreferenceRequest(125, ThemeMode.DARK, true);
        when(preferenceService.updatePreferences(userId, req)).thenReturn(
                new PreferenceResponse(125, ThemeMode.DARK, true, 2, Instant.parse("2026-12-02T15:05:00Z")));

        mvc.perform(put("/api/v1/me/preferences")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fontScale\":125,\"theme\":\"DARK\",\"highContrast\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fontScale").value(125))
                .andExpect(jsonPath("$.theme").value("DARK"))
                .andExpect(jsonPath("$.highContrast").value(true))
                .andExpect(jsonPath("$.revision").value(2));

        verify(preferenceService).updatePreferences(userId, req);
    }

    @Test
    void updatePreferencesRejectsOutOfRangeFontScaleWith400() throws Exception {
        authenticateAs(UUID.randomUUID());

        mvc.perform(put("/api/v1/me/preferences")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fontScale\":200,\"theme\":\"DARK\",\"highContrast\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.fontScale").exists());

        verifyNoInteractions(preferenceService);
    }

    @Test
    void resetPreferencesReturns200WithDefaultValues() throws Exception {
        UUID userId = UUID.randomUUID();
        authenticateAs(userId);
        when(preferenceService.resetPreferences(userId)).thenReturn(
                new PreferenceResponse(100, ThemeMode.LIGHT, false, 3, Instant.parse("2026-12-02T15:10:00Z")));

        mvc.perform(post("/api/v1/me/preferences/reset"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fontScale").value(100))
                .andExpect(jsonPath("$.theme").value("LIGHT"))
                .andExpect(jsonPath("$.revision").value(3));

        verify(preferenceService).resetPreferences(userId);
    }

    private static void authenticateAs(UUID userId) {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "HS256")
                .subject(userId.toString())
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }
}