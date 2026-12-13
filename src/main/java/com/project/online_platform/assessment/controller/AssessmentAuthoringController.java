package com.project.online_platform.assessment.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.assessment.dto.AssessmentResponse;
import com.project.online_platform.assessment.dto.AssessmentSummaryResponse;
import com.project.online_platform.assessment.dto.CreateAssessmentRequest;
import com.project.online_platform.assessment.dto.CreateQuestionRequest;
import com.project.online_platform.assessment.dto.PageResponse;
import com.project.online_platform.assessment.dto.UpdateAssessmentRequest;
import com.project.online_platform.assessment.dto.UpdateQuestionRequest;
import com.project.online_platform.assessment.service.AssessmentAuthoringService;
import com.project.online_platform.assessment.service.AssessmentDraftEditingService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Assessment Authoring", description = "Create, list and publish assessments (PRACTICE or GRADED)")
@SecurityRequirement(name = "bearerAuth")
public class AssessmentAuthoringController {

    private final AssessmentAuthoringService authoringService;
    private final AssessmentDraftEditingService editingService;

    public AssessmentAuthoringController(AssessmentAuthoringService authoringService,
                                         AssessmentDraftEditingService editingService) {
        this.authoringService = authoringService;
        this.editingService = editingService;
    }

    @GetMapping("/courses/{courseId}/assessments")
    @Operation(summary = "List assessments of a course (includes DRAFTs for course team, PUBLISHED only for learners)")
    public PageResponse<AssessmentSummaryResponse> listAssessments(
            @PathVariable UUID courseId,
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) UUID lessonId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return authoringService.listAssessments(
                courseId, UUID.fromString(jwt.getSubject()), lessonId, page, size);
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
                                          @AuthenticationPrincipal Jwt jwt,
                                          @Valid @RequestBody CreateQuestionRequest request) {
        return authoringService.addQuestion(assessmentId, UUID.fromString(jwt.getSubject()), request);
    }

    @PostMapping("/assessments/{assessmentId}/publish")
    @Operation(summary = "Publish an assessment so students can take or download it")
    public AssessmentResponse publishAssessment(@PathVariable UUID assessmentId,
                                                @AuthenticationPrincipal Jwt jwt) {
        return authoringService.publishAssessment(assessmentId, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/assessments/{assessmentId}/authoring")
    @Operation(summary = "Author's view: the assessment with every question, its correct answer and explanation")
    public AssessmentResponse authoringView(@PathVariable UUID assessmentId, @AuthenticationPrincipal Jwt jwt) {
        return editingService.authoringView(assessmentId, UUID.fromString(jwt.getSubject()));
    }

    @PatchMapping("/assessments/{assessmentId}")
    @Operation(summary = "Edit title, description, time limit or max attempts of a DRAFT assessment")
    public AssessmentResponse updateAssessment(@PathVariable UUID assessmentId,
                                               @AuthenticationPrincipal Jwt jwt,
                                               @Valid @RequestBody UpdateAssessmentRequest request) {
        return editingService.updateAssessment(assessmentId, UUID.fromString(jwt.getSubject()), request);
    }

    @PatchMapping("/assessments/{assessmentId}/questions/{questionId}")
    @Operation(summary = "Edit a question of a DRAFT assessment")
    public AssessmentResponse updateQuestion(@PathVariable UUID assessmentId,
                                             @PathVariable UUID questionId,
                                             @AuthenticationPrincipal Jwt jwt,
                                             @Valid @RequestBody UpdateQuestionRequest request) {
        return editingService.updateQuestion(assessmentId, questionId, UUID.fromString(jwt.getSubject()), request);
    }

    @DeleteMapping("/assessments/{assessmentId}/questions/{questionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a question of a DRAFT assessment")
    public void deleteQuestion(@PathVariable UUID assessmentId,
                               @PathVariable UUID questionId,
                               @AuthenticationPrincipal Jwt jwt) {
        editingService.deleteQuestion(assessmentId, questionId, UUID.fromString(jwt.getSubject()));
    }
}
