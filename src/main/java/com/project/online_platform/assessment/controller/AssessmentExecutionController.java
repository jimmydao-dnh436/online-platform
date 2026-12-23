package com.project.online_platform.assessment.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.assessment.dto.AttemptDetailResponse;
import com.project.online_platform.assessment.dto.AttemptResponse;
import com.project.online_platform.assessment.dto.AttemptResultResponse;
import com.project.online_platform.assessment.dto.AttemptSummaryResponse;
import com.project.online_platform.assessment.dto.DraftSavedResponse;
import com.project.online_platform.assessment.dto.GradeEssayRequest;
import com.project.online_platform.assessment.dto.MyAttemptResponse;
import com.project.online_platform.assessment.dto.PageResponse;
import com.project.online_platform.assessment.dto.SaveDraftRequest;
import com.project.online_platform.assessment.dto.SubmitAttemptRequest;
import com.project.online_platform.assessment.model.AttemptStatus;
import com.project.online_platform.assessment.service.AssessmentExecutionService;
import com.project.online_platform.assessment.service.AttemptDraftService;
import com.project.online_platform.assessment.service.AttemptHistoryService;
import com.project.online_platform.assessment.service.StartAttemptResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Assessment Execution & Grading", description = "Take assessments, resume attempts, grade essays")
@SecurityRequirement(name = "bearerAuth")
public class AssessmentExecutionController {

    private final AssessmentExecutionService executionService;
    private final AttemptDraftService draftService;
    private final AttemptHistoryService historyService;

    public AssessmentExecutionController(AssessmentExecutionService executionService,
                                         AttemptDraftService draftService,
                                         AttemptHistoryService historyService) {
        this.executionService = executionService;
        this.draftService = draftService;
        this.historyService = historyService;
    }

    @GetMapping("/me/attempts")
    @Operation(summary = "The signed-in learner's own attempts, newest first, optionally of one course")
    public PageResponse<MyAttemptResponse> listMyAttempts(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) UUID courseId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return historyService.listOwn(UUID.fromString(jwt.getSubject()), courseId, page, size);
    }

    @PostMapping("/assessments/{assessmentId}/attempts")
    @Operation(summary = "Start an attempt (201) or resume the open one (200); hides answers for GRADED mode")
    public ResponseEntity<AttemptResponse> startAttempt(@PathVariable UUID assessmentId,
                                                        @AuthenticationPrincipal Jwt jwt) {
        StartAttemptResult result = executionService.startAttempt(assessmentId, UUID.fromString(jwt.getSubject()));
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.attempt());
    }

    @GetMapping("/attempts/{attemptId}")
    @Operation(summary = "Get attempt details and saved answers to resume after reload")
    public AttemptDetailResponse getAttempt(@PathVariable UUID attemptId,
                                            @AuthenticationPrincipal Jwt jwt) {
        return executionService.getAttemptForResume(attemptId, UUID.fromString(jwt.getSubject()));
    }

    @PutMapping("/attempts/{attemptId}/answers")
    @Operation(summary = "Autosave the answers typed so far (409 DRAFT_REVISION_CONFLICT when the revision is stale)")
    public DraftSavedResponse saveDraft(@PathVariable UUID attemptId,
                                        @AuthenticationPrincipal Jwt jwt,
                                        @Valid @RequestBody SaveDraftRequest request) {
        return draftService.save(attemptId, UUID.fromString(jwt.getSubject()), request);
    }

    @GetMapping("/assessments/{assessmentId}/attempts")
    @Operation(summary = "List attempts of an assessment for grading (instructor/TA)")
    public PageResponse<AttemptSummaryResponse> listAttempts(
            @PathVariable UUID assessmentId,
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) AttemptStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return executionService.listAttemptsForGrading(
                assessmentId, UUID.fromString(jwt.getSubject()), status, page, size);
    }

    @GetMapping("/attempts/{attemptId}/grading")
    @Operation(summary = "View full attempt details for manual grading (instructor/TA)")
    public AttemptResultResponse getAttemptForGrading(@PathVariable UUID attemptId,
                                                      @AuthenticationPrincipal Jwt jwt) {
        return executionService.getAttemptForGrading(attemptId, UUID.fromString(jwt.getSubject()));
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
                                            @AuthenticationPrincipal Jwt jwt,
                                            @Valid @RequestBody GradeEssayRequest request) {
        return executionService.gradeEssayQuestions(attemptId, UUID.fromString(jwt.getSubject()), request);
    }

    @GetMapping("/attempts/{attemptId}/result")
    @Operation(summary = "View attempt result (score at once after submit; key only for PRACTICE)")
    public AttemptResultResponse getResult(@PathVariable UUID attemptId,
                                           @AuthenticationPrincipal Jwt jwt) {
        return executionService.getAttemptResult(attemptId, UUID.fromString(jwt.getSubject()));
    }
}