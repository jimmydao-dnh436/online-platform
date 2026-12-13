package com.project.online_platform.accessibility.controller;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.accessibility.dto.PreferenceResponse;
import com.project.online_platform.accessibility.dto.UpdatePreferenceRequest;
import com.project.online_platform.accessibility.service.PreferenceService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/me/preferences")
@Tag(name = "Accessibility", description = "Display and accessibility preferences (font scale, theme, high contrast)")
@SecurityRequirement(name = "bearerAuth")
public class PreferenceController {

    private final PreferenceService preferenceService;

    public PreferenceController(PreferenceService preferenceService) {
        this.preferenceService = preferenceService;
    }

    @GetMapping
    @Operation(summary = "Get current user's display preferences")
    public PreferenceResponse getPreferences(@AuthenticationPrincipal Jwt jwt) {
        return preferenceService.getPreferences(UUID.fromString(jwt.getSubject()));
    }

    @PutMapping
    @Operation(summary = "Update display preferences")
    public PreferenceResponse updatePreferences(@AuthenticationPrincipal Jwt jwt,
                                                @Valid @RequestBody UpdatePreferenceRequest request) {
        return preferenceService.updatePreferences(UUID.fromString(jwt.getSubject()), request);
    }

    @PostMapping("/reset")
    @Operation(summary = "Reset display preferences to default")
    public PreferenceResponse resetPreferences(@AuthenticationPrincipal Jwt jwt) {
        return preferenceService.resetPreferences(UUID.fromString(jwt.getSubject()));
    }
}