package com.project.online_platform.assessment.service;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.project.online_platform.assessment.dto.DraftSavedResponse;
import com.project.online_platform.assessment.dto.SaveDraftRequest;
import com.project.online_platform.assessment.dto.SubmitAttemptRequest;
import com.project.online_platform.assessment.model.AssessmentAttemptEntity;
import com.project.online_platform.assessment.model.AssessmentEntity;
import com.project.online_platform.assessment.model.AssessmentQuestionEntity;
import com.project.online_platform.assessment.model.AttemptStatus;
import com.project.online_platform.assessment.repository.AssessmentAttemptRepository;
import com.project.online_platform.assessment.repository.AssessmentQuestionRepository;
import com.project.online_platform.assessment.repository.AssessmentRepository;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.shared.security.rbac.Permission;

/**
 * Autosave of the answers a student has typed so far. The draft lives on the attempt row (V22) and is never graded or
 * shown to anyone but its owner; it becomes real answers only when the attempt is submitted (by the student or by the
 * expiry job), which is why this class also knows how to read a stored draft back.
 */
@Service
public class AttemptDraftService {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final TypeReference<LinkedHashMap<String, String>> ANSWER_MAP = new TypeReference<>() {};

    private final AssessmentRepository assessments;
    private final AssessmentQuestionRepository questions;
    private final AssessmentAttemptRepository attempts;
    private final AssessmentAccess access;
    private final AttemptDeadlinePolicy deadlines;
    private final Clock clock;

    public AttemptDraftService(AssessmentRepository assessments, AssessmentQuestionRepository questions,
                               AssessmentAttemptRepository attempts, AssessmentAccess access,
                               AttemptDeadlinePolicy deadlines, Clock clock) {
        this.assessments = assessments;
        this.questions = questions;
        this.attempts = attempts;
        this.access = access;
        this.deadlines = deadlines;
        this.clock = clock;
    }

    @Transactional
    public DraftSavedResponse save(UUID attemptId, UUID studentId, SaveDraftRequest req) {
        AssessmentAttemptEntity attempt = attempts.findById(attemptId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ATTEMPT_NOT_FOUND", "Attempt not found"));
        if (!attempt.getStudentId().equals(studentId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN_ATTEMPT", "This attempt belongs to another student");
        }
        AssessmentEntity assessment = assessments.findById(attempt.getAssessmentId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        access.requireStudent(assessment.getCourseId(), studentId, Permission.ASSESSMENT_TAKE);

        String json = toJson(validated(assessment.getId(), req));
        Instant now = Instant.now(clock);
        // One conditional UPDATE decides: open, not expired and still at the revision the client saw.
        if (attempts.saveDraft(attemptId, req.revision(), json, now, deadlines.cutoff(now)) == 1) {
            return new DraftSavedResponse(req.revision() + 1, now);
        }
        throw refusal(attemptId, now);
    }

    /** The saved draft as questionId to answer text; empty when nothing was saved. */
    public Map<UUID, String> load(UUID attemptId) {
        Map<UUID, String> draft = new LinkedHashMap<>();
        attempts.findDraftAnswersById(attemptId).ifPresent(json -> {
            try {
                JSON.readValue(json, ANSWER_MAP).forEach((question, text) -> draft.put(UUID.fromString(question), text));
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Stored draft of attempt " + attemptId + " is not valid JSON", e);
            }
        });
        return draft;
    }

    /** Explains a zero-row UPDATE by re-reading the row (the statement left it untouched, so this is current). */
    private ApiException refusal(UUID attemptId, Instant now) {
        AssessmentAttemptEntity current = attempts.findById(attemptId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ATTEMPT_NOT_FOUND", "Attempt not found"));
        if (current.getStatus() != AttemptStatus.IN_PROGRESS) {
            return new ApiException(HttpStatus.CONFLICT, "ATTEMPT_NOT_IN_PROGRESS",
                    "The attempt is no longer in progress, so its answers can no longer be saved");
        }
        if (deadlines.isExpired(current, now)) {
            return new ApiException(HttpStatus.CONFLICT, "ATTEMPT_EXPIRED", "The time limit for this attempt has expired");
        }
        return new ApiException(HttpStatus.CONFLICT, "DRAFT_REVISION_CONFLICT",
                "The draft was changed by another request; reload it and retry",
                Map.of("currentRevision", current.getDraftRevision()));
    }

    /** Every answer must name a distinct question of this assessment; a null text is stored as an empty answer. */
    private Map<String, String> validated(UUID assessmentId, SaveDraftRequest req) {
        Set<UUID> known = new HashSet<>();
        for (AssessmentQuestionEntity q : questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)) {
            known.add(q.getId());
        }
        Map<String, String> draft = new LinkedHashMap<>();
        for (SubmitAttemptRequest.AnswerItem item : req.answers()) {
            if (!known.contains(item.questionId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUESTION",
                        "Question does not belong to this assessment: " + item.questionId());
            }
            if (draft.putIfAbsent(item.questionId().toString(), item.answerText() == null ? "" : item.answerText()) != null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "DUPLICATE_QUESTION_ANSWER",
                        "Duplicate answer for question: " + item.questionId());
            }
        }
        return draft;
    }

    private static String toJson(Map<String, String> draft) {
        try {
            return JSON.writeValueAsString(draft);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialise a draft", e);
        }
    }
}
