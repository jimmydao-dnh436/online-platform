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

import com.project.online_platform.assessment.PracticePackageView;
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

    /**
     * Downloads a PRACTICE assessment for offline use. <b>The package deliberately contains the correct answers and
     * explanations</b>: a device without a network has to grade a practice attempt itself, so it needs them. This is
     * a decided product behaviour, not an oversight, and it is acceptable because PRACTICE attempts carry no grade
     * (GRADED assessments are never packaged and are always scored by the server).
     * <p>
     * The only protection is therefore who may download: the Assessment module gives the package only to a learner
     * enrolled in the course, only for a PUBLISHED PRACTICE assessment (see {@code OfflineGuardService}). Do not add
     * answer stripping here without changing the offline grading design; PracticePackagePostgresTest locks the rule.
     */
    @GetMapping("/practice-packages/{assessmentId}")
    @Operation(summary = "Download a PRACTICE assessment package with answers for offline self-grading")
    public PracticePackageView getPracticePackage(@AuthenticationPrincipal Jwt jwt,
                                                  @PathVariable UUID assessmentId) {
        return offlineGuardService.getPracticePackage(UUID.fromString(jwt.getSubject()), assessmentId);
    }

    @PostMapping("/sync")
    @Operation(summary = "Sync offline PRACTICE attempts")
    public OfflineSyncResponse syncOfflineAttempts(@AuthenticationPrincipal Jwt jwt,
                                                   @Valid @RequestBody OfflineSyncRequest request) {
        return offlineGuardService.syncOfflineAttempts(UUID.fromString(jwt.getSubject()), request);
    }
}