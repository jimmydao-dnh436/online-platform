package com.project.online_platform.assessment.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.assessment.dto.AssessmentResponse;
import com.project.online_platform.assessment.dto.AttemptDetailResponse;
import com.project.online_platform.assessment.dto.AttemptResponse;
import com.project.online_platform.assessment.dto.AttemptResultResponse;
import com.project.online_platform.assessment.dto.AttemptSummaryResponse;
import com.project.online_platform.assessment.dto.GradeEssayRequest;
import com.project.online_platform.assessment.dto.PageResponse;
import com.project.online_platform.assessment.dto.SubmitAttemptRequest;
import com.project.online_platform.assessment.model.AssessmentAttemptEntity;
import com.project.online_platform.assessment.model.AssessmentEntity;
import com.project.online_platform.assessment.model.AssessmentMode;
import com.project.online_platform.assessment.model.AssessmentQuestionEntity;
import com.project.online_platform.assessment.model.AssessmentStatus;
import com.project.online_platform.assessment.model.AttemptAnswerEntity;
import com.project.online_platform.assessment.model.AttemptStatus;
import com.project.online_platform.assessment.model.QuestionType;
import com.project.online_platform.assessment.repository.AssessmentAttemptRepository;
import com.project.online_platform.assessment.repository.AssessmentQuestionRepository;
import com.project.online_platform.assessment.repository.AssessmentRepository;
import com.project.online_platform.assessment.repository.AttemptAnswerRepository;
import com.project.online_platform.course.CourseApi;
import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.shared.security.rbac.AccessPolicy;
import com.project.online_platform.shared.security.rbac.CourseRoles;
import com.project.online_platform.shared.security.rbac.Permission;
import com.project.online_platform.shared.security.rbac.RoleCode;

@Service
public class AssessmentExecutionService {

    private static final int MAX_PAGE_SIZE = 50;

    private final AssessmentRepository assessments;
    private final AssessmentQuestionRepository questions;
    private final AssessmentAttemptRepository attempts;
    private final AttemptAnswerRepository answers;
    private final CourseApi courseApi;
    private final LearningApi learningApi;
    private final AccessPolicy accessPolicy;
    private final AttemptScorer scorer;
    private final AttemptDraftService drafts;
    private final AttemptDeadlinePolicy deadlines;
    private final Clock clock;

    public AssessmentExecutionService(AssessmentRepository assessments,
                                      AssessmentQuestionRepository questions,
                                      AssessmentAttemptRepository attempts,
                                      AttemptAnswerRepository answers,
                                      CourseApi courseApi,
                                      LearningApi learningApi,
                                      AccessPolicy accessPolicy,
                                      AttemptScorer scorer,
                                      AttemptDraftService drafts,
                                      AttemptDeadlinePolicy deadlines,
                                      Clock clock) {
        this.assessments = assessments;
        this.questions = questions;
        this.attempts = attempts;
        this.answers = answers;
        this.courseApi = courseApi;
        this.learningApi = learningApi;
        this.accessPolicy = accessPolicy;
        this.scorer = scorer;
        this.drafts = drafts;
        this.deadlines = deadlines;
        this.clock = clock;
    }

    @Transactional
    public StartAttemptResult startAttempt(UUID assessmentId, UUID studentId) {
        AssessmentEntity assessment = assessments.findByIdForUpdate(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        if (assessment.getStatus() != AssessmentStatus.PUBLISHED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ASSESSMENT_NOT_PUBLISHED", "Assessment is not published");
        }
        requireStudentPermission(assessment.getCourseId(), studentId, Permission.ASSESSMENT_TAKE);

        if (assessment.getMode() == AssessmentMode.GRADED && assessment.isGradesPublished()) {
            throw new ApiException(HttpStatus.CONFLICT, "GRADES_ALREADY_PUBLISHED",
                    "Cannot start a new attempt after grades have been published");
        }

        Instant now = Instant.now(clock);
        Optional<AssessmentAttemptEntity> activeOpt = attempts
                .findFirstByAssessmentIdAndStudentIdAndStatusOrderByStartedAtDesc(
                        assessmentId, studentId, AttemptStatus.IN_PROGRESS);
        if (activeOpt.isPresent()) {
            AssessmentAttemptEntity active = activeOpt.get();
            if (active.getDeadlineAt() == null || !now.isAfter(active.getDeadlineAt())) {
                return new StartAttemptResult(AttemptResponse.from(active, loadQuestionDtos(assessment)), false);
            }
        }

        if (assessment.getMaxAttempts() != null) {
            long used = attempts.countByAssessmentIdAndStudentIdAndOfflineSyncFalse(assessmentId, studentId);
            if (used >= assessment.getMaxAttempts()) {
                throw new ApiException(HttpStatus.FORBIDDEN, "MAX_ATTEMPTS_EXCEEDED",
                        "Maximum attempts reached for this assessment");
            }
        }

        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setAssessmentId(assessmentId);
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.IN_PROGRESS);
        if (assessment.getTimeLimitMinutes() != null) {
            attempt.setDeadlineAt(now.plus(Duration.ofMinutes(assessment.getTimeLimitMinutes())));
        }
        AssessmentAttemptEntity saved = attempts.save(attempt);

        return new StartAttemptResult(AttemptResponse.from(saved, loadQuestionDtos(assessment)), true);
    }

    @Transactional(readOnly = true)
    public AttemptDetailResponse getAttemptForResume(UUID attemptId, UUID studentId) {
        AssessmentAttemptEntity attempt = attempts.findById(attemptId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ATTEMPT_NOT_FOUND", "Attempt not found"));
        if (!attempt.getStudentId().equals(studentId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN_ATTEMPT", "This attempt belongs to another student");
        }

        AssessmentEntity assessment = assessments.findById(attempt.getAssessmentId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        requireStudentPermission(assessment.getCourseId(), studentId, Permission.ASSESSMENT_TAKE);

        List<AssessmentQuestionEntity> questionList = questions.findByAssessmentIdOrderByQuestionOrderAsc(assessment.getId());
        // An open attempt has no answer rows yet: what the student typed so far is the autosaved draft.
        Map<UUID, String> savedAnswerMap = answers.findByAttemptId(attemptId).stream()
                .filter(a -> a.getAnswerText() != null)
                .collect(Collectors.toMap(AttemptAnswerEntity::getQuestionId, AttemptAnswerEntity::getAnswerText, (a, b) -> b));
        if (attempt.getStatus() == AttemptStatus.IN_PROGRESS) {
            savedAnswerMap.putAll(drafts.load(attemptId));
        }

        List<AttemptDetailResponse.QuestionWithSavedAnswerDto> items = questionList.stream()
                .map(q -> new AttemptDetailResponse.QuestionWithSavedAnswerDto(
                        q.getId(),
                        q.getQuestionOrder(),
                        q.getQuestionType(),
                        q.getContent(),
                        q.getOptionsJson(),
                        q.getPoints(),
                        savedAnswerMap.get(q.getId())))
                .toList();

        return new AttemptDetailResponse(
                attempt.getId(),
                attempt.getAssessmentId(),
                attempt.getStatus(),
                attempt.getStartedAt(),
                attempt.getDeadlineAt(),
                attempt.getSubmittedAt(),
                attempt.getDraftRevision(),
                items);
    }

    @Transactional(readOnly = true)
    public PageResponse<AttemptSummaryResponse> listAttemptsForGrading(UUID assessmentId,
                                                                       UUID graderId,
                                                                       AttemptStatus status,
                                                                       int page,
                                                                       int size) {
        AssessmentEntity assessment = assessments.findById(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        requireCoursePermission(assessment.getCourseId(), graderId, Permission.ASSESSMENT_GRADE);

        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                // Newest submission first. Attempts still in progress have no submission time: without NULLS LAST,
                // PostgreSQL would put them (the highest value in a descending sort) above everything gradable.
                Sort.by(Sort.Order.desc("submittedAt").nullsLast(), Sort.Order.desc("startedAt")));

        Page<AssessmentAttemptEntity> attemptPage = (status != null)
                ? attempts.findByAssessmentIdAndStatus(assessmentId, status, pageable)
                : attempts.findByAssessmentId(assessmentId, pageable);

        return PageResponse.from(attemptPage.map(AttemptSummaryResponse::from));
    }

    @Transactional(readOnly = true)
    public AttemptResultResponse getAttemptForGrading(UUID attemptId, UUID graderId) {
        AssessmentAttemptEntity attempt = attempts.findById(attemptId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ATTEMPT_NOT_FOUND", "Attempt not found"));
        AssessmentEntity assessment = assessments.findById(attempt.getAssessmentId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        requireCoursePermission(assessment.getCourseId(), graderId, Permission.ASSESSMENT_GRADE);

        List<AssessmentQuestionEntity> questionList = questions.findByAssessmentIdOrderByQuestionOrderAsc(assessment.getId());
        return buildResultInternal(assessment, attempt, questionList, true);
    }

    @Transactional
    public AttemptResultResponse submitAttempt(UUID attemptId, UUID studentId, SubmitAttemptRequest req) {
        // Only the assessment id is read before the lock: loading the attempt first would cache a status that a
        // concurrent submit may be about to change. Locking the assessment row (same order as startAttempt and
        // publishGrades, so no deadlock) serialises this submit against publishGrades, then the attempt is read fresh.
        UUID assessmentId = attempts.findAssessmentIdById(attemptId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ATTEMPT_NOT_FOUND", "Attempt not found"));
        AssessmentEntity assessment = assessments.findByIdForUpdate(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        // The attempt is locked too (after the assessment, the usual order) and loaded only now: an autosave that is
        // in flight has finished by then, so the draft read below is the final one.
        AssessmentAttemptEntity attempt = attempts.findByIdForUpdate(attemptId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ATTEMPT_NOT_FOUND", "Attempt not found"));

        if (!attempt.getStudentId().equals(studentId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN_ATTEMPT", "This attempt belongs to another student");
        }

        if (assessment.getStatus() != AssessmentStatus.PUBLISHED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ASSESSMENT_NOT_PUBLISHED", "Assessment is not published");
        }
        requireStudentPermission(assessment.getCourseId(), studentId, Permission.ASSESSMENT_TAKE);

        List<AssessmentQuestionEntity> questionList = questions.findByAssessmentIdOrderByQuestionOrderAsc(assessment.getId());

        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS) {
            return buildResult(assessment, attempt, questionList);
        }

        // Published grades are final. An attempt left open (for example one without a time limit) must not be
        // scorable afterwards, or the student could read the revealed key and submit it for full marks.
        if (assessment.getMode() == AssessmentMode.GRADED && assessment.isGradesPublished()) {
            throw new ApiException(HttpStatus.CONFLICT, "GRADES_ALREADY_PUBLISHED",
                    "Grades have already been published, so this attempt can no longer be submitted");
        }

        Instant now = Instant.now(clock);
        // A submit a few seconds after the deadline (latency, slow device) is still accepted; see AttemptDeadlinePolicy.
        if (deadlines.isExpired(attempt, now)) {
            throw new ApiException(HttpStatus.CONFLICT, "ATTEMPT_EXPIRED",
                    "The time limit for this attempt has expired");
        }

        Map<UUID, AssessmentQuestionEntity> questionMap = questionList.stream()
                .collect(Collectors.toMap(AssessmentQuestionEntity::getId, Function.identity()));
        Map<UUID, String> submittedMap = new HashMap<>();
        for (SubmitAttemptRequest.AnswerItem item : req.answers()) {
            if (!questionMap.containsKey(item.questionId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUESTION",
                        "Question does not belong to this assessment: " + item.questionId());
            }
            if (submittedMap.putIfAbsent(item.questionId(), item.answerText() == null ? "" : item.answerText()) != null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "DUPLICATE_QUESTION_ANSWER",
                        "Duplicate answer submitted for question: " + item.questionId());
            }
        }

        // The saved draft fills every question the request does not answer; an answer in the request wins.
        Map<UUID, String> finalAnswers = new HashMap<>(drafts.load(attemptId));
        finalAnswers.putAll(submittedMap);
        scorer.scoreAndStore(attempt, questionList, finalAnswers, now);

        return buildResult(assessment, attempt, questionList);
    }

    @Transactional
    public AttemptResultResponse gradeEssayQuestions(UUID attemptId, UUID graderId, GradeEssayRequest req) {
        // 1. Permission first, from rows read without any lock: only a caller who may grade this attempt can ever take
        //    the grading lock, so nobody else can hold it and turn a legitimate grader's request into a 409.
        UUID assessmentId = attempts.findAssessmentIdById(attemptId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ATTEMPT_NOT_FOUND", "Attempt not found"));
        AssessmentEntity assessment = assessments.findById(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        requireCoursePermission(assessment.getCourseId(), graderId, Permission.ASSESSMENT_GRADE);

        // 2. Then lock the attempt without waiting (see the repository): a concurrent grader is answered 409 instead
        //    of being queued. The attempt is loaded here for the first time, so its status is the locked, current one.
        AssessmentAttemptEntity attempt = loadAttemptForGrading(attemptId);
        if (attempt.getStatus() == AttemptStatus.IN_PROGRESS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ATTEMPT_NOT_SUBMITTED", "Cannot grade an in-progress attempt");
        }

        List<AssessmentQuestionEntity> questionList = questions.findByAssessmentIdOrderByQuestionOrderAsc(assessment.getId());
        Map<UUID, AssessmentQuestionEntity> questionMap = questionList.stream()
                .collect(Collectors.toMap(AssessmentQuestionEntity::getId, Function.identity()));

        List<AttemptAnswerEntity> existingAnswers = answers.findByAttemptId(attemptId);
        Map<UUID, AttemptAnswerEntity> answerMap = existingAnswers.stream()
                .collect(Collectors.toMap(AttemptAnswerEntity::getQuestionId, Function.identity()));

        for (GradeEssayRequest.QuestionGrade g : req.grades()) {
            AssessmentQuestionEntity q = questionMap.get(g.questionId());
            if (q == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUESTION", "Question does not belong to this assessment");
            }
            if (q.getQuestionType() != QuestionType.ESSAY) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "NOT_AN_ESSAY_QUESTION",
                        "Only ESSAY questions can be manually graded");
            }
            if (g.earnedPoints().compareTo(q.getPoints()) > 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "SCORE_EXCEEDS_MAX",
                        "Earned points cannot exceed question max points (" + q.getPoints() + ")");
            }
            AttemptAnswerEntity ans = answerMap.get(g.questionId());
            if (ans != null) {
                ans.setEarnedPoints(g.earnedPoints());
                ans.setInstructorFeedback(g.instructorFeedback());
                answers.save(ans);
            }
        }

        boolean allGraded = existingAnswers.stream().allMatch(a -> a.getEarnedPoints() != null);
        BigDecimal recalculatedTotal = existingAnswers.stream()
                .map(AttemptAnswerEntity::getEarnedPoints)
                .filter(p -> p != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        attempt.setScore(recalculatedTotal);
        attempt.setStatus(allGraded ? AttemptStatus.GRADED : AttemptStatus.SUBMITTED);
        attempts.save(attempt);

        return buildResultInternal(assessment, attempt, questionList, true);
    }

    @Transactional
    public AssessmentResponse publishGrades(UUID assessmentId, UUID callerId) {
        AssessmentEntity assessment = assessments.findByIdForUpdate(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        CourseRoles roles = requireCoursePermission(assessment.getCourseId(), callerId, Permission.ASSESSMENT_GRADES_PUBLISH);

        if (attempts.existsByAssessmentIdAndStatus(assessmentId, AttemptStatus.SUBMITTED)) {
            throw new ApiException(HttpStatus.CONFLICT, "UNGRADED_ATTEMPTS_REMAIN",
                    "Cannot publish grades while submitted attempts still have ungraded essay questions");
        }

        assessment.setGradesPublished(true);
        assessments.save(assessment);

        boolean canAuthor = accessPolicy.allows(roles, Permission.ASSESSMENT_UPDATE);
        List<AssessmentResponse.QuestionDto> questionDtos = questions
                .findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)
                .stream()
                .map(q -> canAuthor
                        ? AssessmentResponse.QuestionDto.withAnswer(q)
                        : AssessmentResponse.QuestionDto.withoutAnswer(q))
                .toList();
        return AssessmentResponse.from(assessment, questionDtos);
    }

    @Transactional(readOnly = true)
    public AttemptResultResponse getAttemptResult(UUID attemptId, UUID studentId) {
        AssessmentAttemptEntity attempt = attempts.findById(attemptId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ATTEMPT_NOT_FOUND", "Attempt not found"));
        if (!attempt.getStudentId().equals(studentId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN_ATTEMPT", "This attempt belongs to another student");
        }
        AssessmentEntity assessment = assessments.findById(attempt.getAssessmentId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        requireStudentPermission(assessment.getCourseId(), studentId, Permission.ASSESSMENT_TAKE);

        List<AssessmentQuestionEntity> questionList = questions.findByAssessmentIdOrderByQuestionOrderAsc(assessment.getId());
        return buildResult(assessment, attempt, questionList);
    }

    /** Loads the attempt under the no-wait grading lock; a lock held by another grader becomes 409 CONCURRENT_UPDATE. */
    private AssessmentAttemptEntity loadAttemptForGrading(UUID attemptId) {
        try {
            return attempts.findByIdForGrading(attemptId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ATTEMPT_NOT_FOUND", "Attempt not found"));
        } catch (PessimisticLockingFailureException e) {
            throw new ApiException(HttpStatus.CONFLICT, "CONCURRENT_UPDATE",
                    "The attempt is being graded by another request, please retry");
        }
    }

    private List<AssessmentResponse.QuestionDto> loadQuestionDtos(AssessmentEntity assessment) {
        return questions.findByAssessmentIdOrderByQuestionOrderAsc(assessment.getId())
                .stream()
                .map(q -> assessment.getMode() == AssessmentMode.PRACTICE
                        ? AssessmentResponse.QuestionDto.withAnswer(q)
                        : AssessmentResponse.QuestionDto.withoutAnswer(q))
                .toList();
    }

    private CourseRoles requireCoursePermission(UUID courseId, UUID userId, Permission permission) {
        CourseRoles roles = courseApi.courseRolesOf(courseId, userId);
        if (!accessPolicy.allows(roles, permission)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ASSESSMENT_FORBIDDEN",
                    "You do not have permission to perform this action on this assessment");
        }
        return roles;
    }

    private void requireStudentPermission(UUID courseId, UUID userId, Permission permission) {
        CourseRoles roles = courseApi.courseRolesOf(courseId, userId);
        Set<RoleCode> extraRoles = learningApi.isEnrolled(userId, courseId)
                ? Set.of(RoleCode.STUDENT)
                : Set.of();
        if (!accessPolicy.allows(roles, extraRoles, permission)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ASSESSMENT_FORBIDDEN",
                    "You do not have permission to perform this action on this assessment");
        }
    }

    private AttemptResultResponse buildResult(AssessmentEntity assessment,
                                              AssessmentAttemptEntity attempt,
                                              List<AssessmentQuestionEntity> questionList) {
        // An unsubmitted attempt never sees the key or the explanations: it could still use them in its own submission.
        boolean revealGrades = attempt.getStatus() != AttemptStatus.IN_PROGRESS
                && (assessment.getMode() == AssessmentMode.PRACTICE || assessment.isGradesPublished());
        return buildResultInternal(assessment, attempt, questionList, revealGrades);
    }

    private AttemptResultResponse buildResultInternal(AssessmentEntity assessment,
                                                      AssessmentAttemptEntity attempt,
                                                      List<AssessmentQuestionEntity> questionList,
                                                      boolean revealGrades) {
        Map<UUID, AttemptAnswerEntity> ansMap = answers.findByAttemptId(attempt.getId()).stream()
                .collect(Collectors.toMap(AttemptAnswerEntity::getQuestionId, Function.identity()));

        List<AttemptResultResponse.QuestionResultDto> detailDtos = new ArrayList<>();
        for (AssessmentQuestionEntity q : questionList) {
            AttemptAnswerEntity ans = ansMap.get(q.getId());
            detailDtos.add(new AttemptResultResponse.QuestionResultDto(
                    q.getId(),
                    q.getQuestionOrder(),
                    q.getQuestionType(),
                    q.getContent(),
                    ans != null ? ans.getAnswerText() : null,
                    revealGrades ? q.getCorrectAnswer() : null,
                    revealGrades ? q.getExplanation() : null,
                    revealGrades && ans != null ? ans.getEarnedPoints() : null,
                    q.getPoints(),
                    revealGrades && ans != null ? ans.getInstructorFeedback() : null));
        }

        return new AttemptResultResponse(
                attempt.getId(),
                assessment.getId(),
                attempt.getStatus(),
                revealGrades,
                revealGrades ? attempt.getScore() : null,
                assessment.getTotalPoints(),
                attempt.getSubmittedAt(),
                detailDtos);
    }
}