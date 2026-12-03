package com.project.online_platform.assessment.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.assessment.dto.AssessmentResponse;
import com.project.online_platform.assessment.dto.CreateAssessmentRequest;
import com.project.online_platform.assessment.dto.CreateQuestionRequest;
import com.project.online_platform.assessment.service.AssessmentAuthoringService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Assessment Authoring", description = "Create and publish assessments (PRACTICE or GRADED)")
@SecurityRequirement(name = "bearerAuth")
public class AssessmentAuthoringController {

    private final AssessmentAuthoringService authoringService;

    public AssessmentAuthoringController(AssessmentAuthoringService authoringService) {
        this.authoringService = authoringService;
    }

    @PostMapping("/courses/{courseId}/assessments")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a new assessment (PRACTICE or GRADED)")
    public AssessmentResponse createAssessment(@PathVariable UUID courseId,
                                               @AuthenticationPrincipal Jwt jwt,
                                               @Valid @RequestBody CreateAssessmentRequest request) {
        return authoringService.createAssessment(courseId, UUID.fromString(jwt.getSubject()), request);
    }

    @PostMapping("/assessments/{assessmentId}/questions")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a question to an assessment")
    public AssessmentResponse addQuestion(@PathVariable UUID assessmentId,
                                          @Valid @RequestBody CreateQuestionRequest request) {
        return authoringService.addQuestion(assessmentId, request);
    }

    @PostMapping("/assessments/{assessmentId}/publish")
    @Operation(summary = "Publish an assessment so students can take or download it")
    public AssessmentResponse publishAssessment(@PathVariable UUID assessmentId) {
        return authoringService.publishAssessment(assessmentId);
    }
}