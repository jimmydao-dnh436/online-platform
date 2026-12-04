package com.project.online_platform.offline.controller;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.assessment.dto.AssessmentResponse;
import com.project.online_platform.offline.dto.OfflineSyncRequest;
import com.project.online_platform.offline.dto.OfflineSyncResponse;
import com.project.online_platform.offline.service.OfflineGuardService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/offline")
@Tag(name = "Offline Sync", description = "Download PRACTICE packages and sync offline queue securely")
@SecurityRequirement(name = "bearerAuth")
public class OfflineSyncController {

    private final OfflineGuardService offlineGuardService;

    public OfflineSyncController(OfflineGuardService offlineGuardService) {
        this.offlineGuardService = offlineGuardService;
    }

    @GetMapping("/practice-packages/{assessmentId}")
    @Operation(summary = "Download a PRACTICE assessment package with answers for offline self-grading")
    public AssessmentResponse getPracticePackage(@AuthenticationPrincipal Jwt jwt,
                                                 @PathVariable UUID assessmentId) {
        return offlineGuardService.getPracticePackage(UUID.fromString(jwt.getSubject()), assessmentId);
    }

    @PostMapping("/sync")
    @Operation(summary = "Sync offline PRACTICE attempts (blocks GRADED submissions and LOCKED accounts)")
    public OfflineSyncResponse syncOfflineAttempts(@AuthenticationPrincipal Jwt jwt,
                                                   @Valid @RequestBody OfflineSyncRequest request) {
        return offlineGuardService.syncOfflineAttempts(UUID.fromString(jwt.getSubject()), request);
    }
}