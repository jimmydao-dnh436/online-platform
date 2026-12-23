package com.project.online_platform.assessment.service;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.assessment.dto.AssessmentResponse;
import com.project.online_platform.assessment.dto.UpdateAssessmentRequest;
import com.project.online_platform.assessment.dto.UpdateQuestionRequest;
import com.project.online_platform.assessment.model.AssessmentEntity;
import com.project.online_platform.assessment.model.AssessmentMode;
import com.project.online_platform.assessment.model.AssessmentQuestionEntity;
import com.project.online_platform.assessment.model.AssessmentStatus;
import com.project.online_platform.assessment.repository.AssessmentQuestionRepository;
import com.project.online_platform.assessment.repository.AssessmentRepository;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.shared.security.rbac.Permission;

/**
 * What an author may still do to an assessment while it is a DRAFT: read it with its key, change its settings,
 * edit and delete questions. Every change takes the assessment row lock first (like add-question, publish and start),
 * so two edits can never both recompute {@code total_points} from a stale list of questions, and an edit cannot slip
 * in between the status check and a publish.
 */
@Service
public class AssessmentDraftEditingService {

    private final AssessmentRepository assessments;
    private final AssessmentQuestionRepository questions;
    private final AssessmentAccess access;

    public AssessmentDraftEditingService(AssessmentRepository assessments, AssessmentQuestionRepository questions,
                                         AssessmentAccess access) {
        this.assessments = assessments;
        this.questions = questions;
        this.access = access;
    }

    /** The assessment with every question and its key, in any status: the author wrote the key, so it is not secret. */
    @Transactional(readOnly = true)
    public AssessmentResponse authoringView(UUID assessmentId, UUID callerId) {
        AssessmentEntity assessment = find(assessmentId);
        access.requireCourse(assessment.getCourseId(), callerId, Permission.ASSESSMENT_UPDATE);
        return response(assessment, questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId));
    }

    @Transactional
    public AssessmentResponse updateAssessment(UUID assessmentId, UUID callerId, UpdateAssessmentRequest req) {
        AssessmentEntity assessment = lockDraft(assessmentId, callerId);
        boolean clearTimeLimit = Boolean.TRUE.equals(req.clearTimeLimitMinutes());
        boolean clearMaxAttempts = Boolean.TRUE.equals(req.clearMaxAttempts());
        // Validated before anything is changed, so a refused request leaves the draft untouched.
        if (clearTimeLimit && req.timeLimitMinutes() != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CONFLICTING_FIELDS",
                    "timeLimitMinutes cannot be combined with clearTimeLimitMinutes");
        }
        if (clearMaxAttempts && req.maxAttempts() != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CONFLICTING_FIELDS",
                    "maxAttempts cannot be combined with clearMaxAttempts");
        }
        // A GRADED assessment always has a finite attempt limit (creation defaults it to 1); only PRACTICE may be unlimited.
        if (clearMaxAttempts && assessment.getMode() == AssessmentMode.GRADED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UNLIMITED_ATTEMPTS_NOT_ALLOWED",
                    "A GRADED assessment needs a finite number of attempts");
        }
        if (req.title() != null) {
            assessment.setTitle(req.title());
        }
        if (req.description() != null) {
            assessment.setDescription(req.description().isBlank() ? null : req.description());
        }
        if (clearTimeLimit) {
            assessment.setTimeLimitMinutes(null);
        } else if (req.timeLimitMinutes() != null) {
            assessment.setTimeLimitMinutes(req.timeLimitMinutes());
        }
        if (clearMaxAttempts) {
            assessment.setMaxAttempts(null);
        } else if (req.maxAttempts() != null) {
            assessment.setMaxAttempts(req.maxAttempts());
        }
        assessments.save(assessment);
        return response(assessment, questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId));
    }

    @Transactional
    public AssessmentResponse updateQuestion(UUID assessmentId, UUID questionId, UUID callerId,
                                             UpdateQuestionRequest req) {
        AssessmentEntity assessment = lockDraft(assessmentId, callerId);
        List<AssessmentQuestionEntity> all = questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId);
        AssessmentQuestionEntity q = findQuestion(all, questionId);

        var type = req.questionType() != null ? req.questionType() : q.getQuestionType();
        String options = req.optionsJson() != null ? blankToNull(req.optionsJson()) : q.getOptionsJson();
        String correct = req.correctAnswer() != null ? blankToNull(req.correctAnswer()) : q.getCorrectAnswer();
        QuestionValidator.validate(type, options, correct);
        int order = req.questionOrder() != null ? req.questionOrder() : q.getQuestionOrder();
        if (all.stream().anyMatch(other -> !other.getId().equals(questionId) && other.getQuestionOrder() == order)) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_QUESTION_ORDER",
                    "Question order " + order + " already exists in this assessment");
        }
        BigDecimal points = req.points() != null ? req.points() : q.getPoints();
        // total_points is NUMERIC(6,2): refuse before saving so an overflow is a 400 and not a database error.
        BigDecimal total = all.stream().filter(other -> !other.getId().equals(questionId))
                .map(AssessmentQuestionEntity::getPoints).reduce(points, BigDecimal::add);
        requireTotalFits(total);

        q.setQuestionType(type);
        q.setOptionsJson(options);
        q.setCorrectAnswer(correct);
        q.setQuestionOrder(order);
        q.setPoints(points);
        if (req.content() != null) {
            q.setContent(req.content());
        }
        if (req.explanation() != null) {
            q.setExplanation(blankToNull(req.explanation()));
        }
        questions.save(q);
        assessment.setTotalPoints(total);
        assessments.save(assessment);
        return response(assessment, all);
    }

    @Transactional
    public void deleteQuestion(UUID assessmentId, UUID questionId, UUID callerId) {
        AssessmentEntity assessment = lockDraft(assessmentId, callerId);
        List<AssessmentQuestionEntity> all = questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId);
        AssessmentQuestionEntity q = findQuestion(all, questionId);
        questions.delete(q);
        // Question orders are left as they are: the remaining questions keep their numbers, gaps are allowed.
        assessment.setTotalPoints(all.stream().filter(other -> other != q)
                .map(AssessmentQuestionEntity::getPoints).reduce(BigDecimal.ZERO, BigDecimal::add));
        assessments.save(assessment);
    }

    private AssessmentEntity find(UUID assessmentId) {
        return assessments.findById(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
    }

    /** Checks the author's permission, then locks the assessment and refuses anything but a DRAFT. */
    private AssessmentEntity lockDraft(UUID assessmentId, UUID callerId) {
        UUID courseId = assessments.findCourseIdById(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        access.requireCourse(courseId, callerId, Permission.ASSESSMENT_UPDATE);
        AssessmentEntity assessment = assessments.findByIdForUpdate(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        if (assessment.getStatus() != AssessmentStatus.DRAFT) {
            throw new ApiException(HttpStatus.CONFLICT, "ASSESSMENT_LOCKED",
                    "Cannot modify a published assessment");
        }
        return assessment;
    }

    private static AssessmentQuestionEntity findQuestion(List<AssessmentQuestionEntity> all, UUID questionId) {
        return all.stream().filter(q -> q.getId().equals(questionId)).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QUESTION_NOT_FOUND", "Question not found"));
    }

    private static void requireTotalFits(BigDecimal total) {
        if (total.compareTo(QuestionValidator.MAX_TOTAL_POINTS) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TOTAL_POINTS_TOO_LARGE",
                    "The total points of an assessment cannot exceed " + QuestionValidator.MAX_TOTAL_POINTS);
        }
    }

    private static String blankToNull(String value) {
        return value.isBlank() ? null : value;
    }

    private static AssessmentResponse response(AssessmentEntity assessment, List<AssessmentQuestionEntity> all) {
        return AssessmentResponse.from(assessment, all.stream()
                .sorted(Comparator.comparingInt(AssessmentQuestionEntity::getQuestionOrder))
                .map(AssessmentResponse.QuestionDto::withAnswer).toList());
    }
}
