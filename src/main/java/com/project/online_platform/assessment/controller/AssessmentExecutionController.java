package com.project.online_platform.assessment.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.assessment.dto.AssessmentResponse;
import com.project.online_platform.assessment.dto.AttemptResponse;
import com.project.online_platform.assessment.dto.AttemptResultResponse;
import com.project.online_platform.assessment.dto.GradeEssayRequest;
import com.project.online_platform.assessment.dto.SubmitAttemptRequest;
import com.project.online_platform.assessment.service.AssessmentExecutionService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Assessment Execution & Grading", description = "Take assessments, auto-grade MCQs, grade essays and publish grades")
@SecurityRequirement(name = "bearerAuth")
public class AssessmentExecutionController {

    private final AssessmentExecutionService executionService;

    public AssessmentExecutionController(AssessmentExecutionService executionService) {
        this.executionService = executionService;
    }

    @PostMapping("/assessments/{assessmentId}/attempts")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Start a new assessment attempt (hides answers for GRADED mode)")
    public AttemptResponse startAttempt(@PathVariable UUID assessmentId,
                                        @AuthenticationPrincipal Jwt jwt) {
        return executionService.startAttempt(assessmentId, UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/attempts/{attemptId}/submit")
    @Operation(summary = "Submit answers for an attempt (auto-grades MULTIPLE_CHOICE)")
    public AttemptResultResponse submitAttempt(@PathVariable UUID attemptId,
                                               @AuthenticationPrincipal Jwt jwt,
                                               @Valid @RequestBody SubmitAttemptRequest request) {
        return executionService.submitAttempt(attemptId, UUID.fromString(jwt.getSubject()), request);
    }

    @PutMapping("/attempts/{attemptId}/grade")
    @Operation(summary = "Grade essay questions and add instructor feedback (UC-ASM-06)")
    public AttemptResultResponse gradeEssay(@PathVariable UUID attemptId,
                                            @Valid @RequestBody GradeEssayRequest request) {
        return executionService.gradeEssayQuestions(attemptId, request);
    }

    @PostMapping("/assessments/{assessmentId}/publish-grades")
    @Operation(summary = "Publish grades and correct answers for a GRADED assessment (UC-ASM-06)")
    public AssessmentResponse publishGrades(@PathVariable UUID assessmentId) {
        return executionService.publishGrades(assessmentId);
    }

    @GetMapping("/attempts/{attemptId}/result")
    @Operation(summary = "View attempt result (hides score & answers until grades are published)")
    public AttemptResultResponse getResult(@PathVariable UUID attemptId,
                                           @AuthenticationPrincipal Jwt jwt) {
        return executionService.getAttemptResult(attemptId, UUID.fromString(jwt.getSubject()));
    }
}