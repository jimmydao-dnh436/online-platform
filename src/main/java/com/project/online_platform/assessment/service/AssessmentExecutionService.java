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
import com.project.online_platform.shared.web.Pages;
import com.project.online_platform.user.UserApi;
import com.project.online_platform.user.UserSummary;

@Service
public class AssessmentExecutionService {

    private static final int MAX_PAGE_SIZE = 50;

    private final AssessmentRepository assessments;
    private final AssessmentQuestionRepository questions;
    private final AssessmentAttemptRepository attempts;
    private final AttemptAnswerRepository answers;
    private final CourseApi courseApi;
    private final LearningApi learningApi;
    private final UserApi userApi;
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
                                      UserApi userApi,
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
        this.userApi = userApi;
        this.accessPolicy = accessPolicy;
        this.scorer = scorer;
        this.drafts = drafts;
        this.deadlines = deadlines;
        this.clock = clock;
    }

    @Transactional
    public StartAttemptResult startAttempt(UUID assessmentId, UUID studentId) {
        // Permission first, without a lock: a caller with no right must not queue behind (or hold up) the learners.
        requireStudentPermission(courseOf(assessmentId), studentId, Permission.ASSESSMENT_TAKE);
        AssessmentEntity assessment = assessments.findByIdForUpdate(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        if (assessment.getStatus() != AssessmentStatus.PUBLISHED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ASSESSMENT_NOT_PUBLISHED", "Assessment is not published");
        }

        Instant now = Instant.now(clock);
        Optional<AssessmentAttemptEntity> activeOpt = attempts
                .findFirstByAssessmentIdAndStudentIdAndStatusOrderByStartedAtDesc(
                        assessmentId, studentId, AttemptStatus.IN_PROGRESS);
        if (activeOpt.isPresent()) {
            AssessmentAttemptEntity active = activeOpt.get();
            // The grace period counts here too: an attempt that submit would still accept is the one to resume.
            if (!deadlines.isExpired(active, now)) {
                return new StartAttemptResult(AttemptResponse.from(active, loadQuestionDtos(assessment)), false);
            }
        }

        // Only a new attempt needs an available course; an open one (above) can still be finished.
        if (!courseApi.isAvailableToLearners(assessment.getCourseId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "COURSE_NOT_AVAILABLE", "This course is not available right now");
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
                assessment.getTitle(),
                assessment.getCourseId(),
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
                Pages.index(page, Math.min(Math.max(size, 1), MAX_PAGE_SIZE)),
                Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                // Newest submission first. Attempts still in progress have no submission time: without NULLS LAST,
                // PostgreSQL would put them (the highest value in a descending sort) above everything gradable.
                Sort.by(Sort.Order.desc("submittedAt").nullsLast(), Sort.Order.desc("startedAt")));

        Page<AssessmentAttemptEntity> attemptPage = (status != null)
                ? attempts.findByAssessmentIdAndStatus(assessmentId, status, pageable)
                : attempts.findByAssessmentId(assessmentId, pageable);

        // One lookup for the whole page.
        Map<UUID, UserSummary> students = userApi.summaries(
                attemptPage.stream().map(AssessmentAttemptEntity::getStudentId).collect(Collectors.toSet()));
        return PageResponse.from(attemptPage.map(a -> AttemptSummaryResponse.from(a, students.get(a.getStudentId()))));
    }

    @Transactional(readOnly = true)
    public AttemptResultResponse getAttemptForGrading(UUID attemptId, UUID graderId) {
        AssessmentAttemptEntity attempt = attempts.findById(attemptId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ATTEMPT_NOT_FOUND", "Attempt not found"));
        AssessmentEntity assessment = assessments.findById(attempt.getAssessmentId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        requireCoursePermission(assessment.getCourseId(), graderId, Permission.ASSESSMENT_GRADE);
        requireNotOwnAttempt(attempt.getStudentId(), graderId);

        List<AssessmentQuestionEntity> questionList = questions.findByAssessmentIdOrderByQuestionOrderAsc(assessment.getId());
        return buildGradingView(assessment, attempt, questionList);
    }

    @Transactional
    public AttemptResultResponse submitAttempt(UUID attemptId, UUID studentId, SubmitAttemptRequest req) {
        // The time the request arrived: waiting for the row locks below must not turn a submit that was in time into
        // a late one.
        Instant now = Instant.now(clock);
        // Only ids are read before the lock: loading the attempt first would cache a status that a concurrent submit
        // may be about to change. Ownership and permission are decided here, so a caller with no right takes no lock.
        UUID assessmentId = attempts.findAssessmentIdById(attemptId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ATTEMPT_NOT_FOUND", "Attempt not found"));
        if (!attempts.findStudentIdById(attemptId).map(studentId::equals).orElse(false)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN_ATTEMPT", "This attempt belongs to another student");
        }
        requireStudentPermission(courseOf(assessmentId), studentId, Permission.ASSESSMENT_TAKE);
        // Locking the assessment row (same order as startAttempt and the expiry job, so no deadlock) serialises this
        // submit against them.
        AssessmentEntity assessment = assessments.findByIdForUpdate(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        // The attempt is locked too (after the assessment, the usual order) and loaded only now: an autosave that is
        // in flight has finished by then, so the draft read below is the final one.
        AssessmentAttemptEntity attempt = attempts.findByIdForUpdate(attemptId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ATTEMPT_NOT_FOUND", "Attempt not found"));

        if (assessment.getStatus() != AssessmentStatus.PUBLISHED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ASSESSMENT_NOT_PUBLISHED", "Assessment is not published");
        }

        List<AssessmentQuestionEntity> questionList = questions.findByAssessmentIdOrderByQuestionOrderAsc(assessment.getId());

        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS) {
            return buildResult(assessment, attempt, questionList);
        }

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
        // 1. Permission first, from rows read without any lock, so a caller with no grading right never holds the
        //    grading lock. Another grader, a submit or the expiry job can still hold it, hence the 409 below.
        UUID assessmentId = attempts.findAssessmentIdById(attemptId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ATTEMPT_NOT_FOUND", "Attempt not found"));
        AssessmentEntity assessment = assessments.findById(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        requireCoursePermission(assessment.getCourseId(), graderId, Permission.ASSESSMENT_GRADE);
        requireNotOwnAttempt(attempts.findStudentIdById(attemptId).orElse(null), graderId);

        // 2. Then lock the attempt without waiting (see the repository): a concurrent grader is answered 409 instead
        //    of being queued. The attempt is loaded here for the first time, so its status is the locked, current one.
        AssessmentAttemptEntity attempt = loadAttemptForGrading(attemptId);
        // An offline practice record is history, not a submission: it has no answer rows and its score is
        // deliberately null, so "grading" it would store nothing and silently turn the score into 0.
        if (attempt.isOfflineSync()) {
            throw new ApiException(HttpStatus.CONFLICT, "ATTEMPT_NOT_GRADABLE",
                    "An offline practice record is not a submission and cannot be graded");
        }
        if (attempt.getStatus() == AttemptStatus.IN_PROGRESS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ATTEMPT_NOT_SUBMITTED", "Cannot grade an in-progress attempt");
        }
        // Checked under the lock: the grader must have seen the grades that this request is about to replace.
        if (req.expectedVersion() != attempt.getVersion()) {
            throw new ApiException(HttpStatus.CONFLICT, "GRADE_VERSION_CONFLICT",
                    "The attempt was changed since you opened it; reload it and grade again",
                    Map.of("currentVersion", attempt.getVersion()));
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

        attempts.forceVersionIncrement(attempt);
        attempt.setScore(recalculatedTotal);
        attempt.setStatus(allGraded ? AttemptStatus.GRADED : AttemptStatus.SUBMITTED);
        // Flushed so that the version in the response is the one the database now holds.
        attempts.saveAndFlush(attempt);

        return buildGradingView(assessment, attempt, questionList);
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

    private UUID courseOf(UUID assessmentId) {
        return assessments.findCourseIdById(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
    }

    /** Nobody marks their own work, whatever course role they hold. */
    private static void requireNotOwnAttempt(UUID studentId, UUID graderId) {
        if (graderId.equals(studentId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "CANNOT_GRADE_OWN_ATTEMPT", "You cannot grade your own attempt");
        }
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

    /**
     * The student's view. Nothing is exposed while the attempt is IN_PROGRESS: the key could still be used in its own
     * submission. Once it is submitted the score, the earned points and the instructor feedback are shown at once, for
     * every mode; an attempt with ungraded essays is still SUBMITTED and shows only the points scored so far. The key
     * and the explanations are shown only for PRACTICE, never for GRADED.
     */
    private AttemptResultResponse buildResult(AssessmentEntity assessment,
                                              AssessmentAttemptEntity attempt,
                                              List<AssessmentQuestionEntity> questionList) {
        boolean submitted = attempt.getStatus() != AttemptStatus.IN_PROGRESS;
        return buildResultInternal(assessment, attempt, questionList, submitted,
                submitted && assessment.getMode() == AssessmentMode.PRACTICE, false);
    }

    /** The grader's view: everything, plus who the student is and the version to send back with a grade. */
    private AttemptResultResponse buildGradingView(AssessmentEntity assessment,
                                                   AssessmentAttemptEntity attempt,
                                                   List<AssessmentQuestionEntity> questionList) {
        return buildResultInternal(assessment, attempt, questionList, true, true, true);
    }

    private AttemptResultResponse buildResultInternal(AssessmentEntity assessment,
                                                      AssessmentAttemptEntity attempt,
                                                      List<AssessmentQuestionEntity> questionList,
                                                      boolean showScore,
                                                      boolean showKey,
                                                      boolean forGrader) {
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
                    showKey ? q.getCorrectAnswer() : null,
                    showKey ? q.getExplanation() : null,
                    showScore && ans != null ? ans.getEarnedPoints() : null,
                    q.getPoints(),
                    showScore && ans != null ? ans.getInstructorFeedback() : null));
        }

        UserSummary student = forGrader
                ? userApi.summaries(Set.of(attempt.getStudentId())).get(attempt.getStudentId())
                : null;
        return new AttemptResultResponse(
                attempt.getId(),
                assessment.getId(),
                assessment.getTitle(),
                assessment.getCourseId(),
                attempt.getStatus(),
                showScore ? attempt.getScore() : null,
                assessment.getTotalPoints(),
                attempt.getSubmittedAt(),
                detailDtos,
                forGrader ? attempt.getStudentId() : null,
                student == null ? null : student.displayName(),
                student == null ? null : student.username(),
                forGrader ? attempt.getVersion() : null);
    }
}