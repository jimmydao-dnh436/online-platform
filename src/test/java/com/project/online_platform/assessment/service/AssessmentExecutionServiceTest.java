package com.project.online_platform.assessment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.project.online_platform.assessment.dto.AttemptResponse;
import com.project.online_platform.assessment.dto.AttemptResultResponse;
import com.project.online_platform.assessment.dto.GradeEssayRequest;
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
import com.project.online_platform.shared.security.rbac.CourseRoles;
import com.project.online_platform.shared.security.rbac.RbacTestPolicies;
import com.project.online_platform.user.UserApi;

@ExtendWith(MockitoExtension.class)
class AssessmentExecutionServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");

    @Mock
    private AssessmentRepository assessments;
    @Mock
    private AssessmentQuestionRepository questions;
    @Mock
    private AssessmentAttemptRepository attempts;
    @Mock
    private AttemptAnswerRepository answers;
    @Mock
    private CourseApi courseApi;
    @Mock
    private LearningApi learningApi;
    @Mock
    private UserApi userApi;
    @Mock
    private AttemptDraftService drafts;

    private AssessmentExecutionService service;
    private UUID courseId;
    private UUID assessmentId;
    private UUID studentId;
    private UUID instructorId;
    private AssessmentEntity gradedExam;

    @BeforeEach
    void setUp() {
        service = new AssessmentExecutionService(
                assessments,
                questions,
                attempts,
                answers,
                courseApi,
                learningApi,
                userApi,
                RbacTestPolicies.seededPolicy(),
                new AttemptScorer(answers, attempts),
                drafts,
                new AttemptDeadlinePolicy(30),
                Clock.fixed(NOW, ZoneOffset.UTC));

        courseId = UUID.randomUUID();
        assessmentId = UUID.randomUUID();
        studentId = UUID.randomUUID();
        instructorId = UUID.randomUUID();

        gradedExam = new AssessmentEntity();
        gradedExam.setId(assessmentId);
        gradedExam.setCourseId(courseId);
        gradedExam.setMode(AssessmentMode.GRADED);
        gradedExam.setStatus(AssessmentStatus.PUBLISHED);
        gradedExam.setTimeLimitMinutes(30);
        gradedExam.setMaxAttempts(1);
        gradedExam.setTotalPoints(BigDecimal.TEN);

        lenient().when(assessments.findCourseIdById(assessmentId)).thenReturn(Optional.of(courseId));
        lenient().when(courseApi.isAvailableToLearners(courseId)).thenReturn(true);
        lenient().when(courseApi.courseRolesOf(courseId, studentId)).thenReturn(CourseRoles.NONE);
        lenient().when(learningApi.isEnrolled(studentId, courseId)).thenReturn(true);
        lenient().when(courseApi.courseRolesOf(courseId, instructorId)).thenReturn(CourseRoles.courseAdmin());
    }

    @Test
    void startAttemptHidesCorrectAnswersAndSetsServerDeadline() {
        AssessmentQuestionEntity q = mcqQuestion(UUID.randomUUID(), "Tomcat", new BigDecimal("10.00"));
        when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(attempts.findFirstByAssessmentIdAndStudentIdAndStatusOrderByStartedAtDesc(
                assessmentId, studentId, AttemptStatus.IN_PROGRESS)).thenReturn(Optional.empty());
        when(attempts.countByAssessmentIdAndStudentIdAndOfflineSyncFalse(assessmentId, studentId)).thenReturn(0L);
        when(attempts.save(any())).thenAnswer(inv -> {
            AssessmentAttemptEntity a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q));

        StartAttemptResult started = service.startAttempt(assessmentId, studentId);
        AttemptResponse response = started.attempt();

        assertThat(started.created()).isTrue();

        assertThat(response.deadlineAt()).isEqualTo(Instant.parse("2026-12-03T12:30:00Z"));
        assertThat(response.questions()).hasSize(1);
        assertThat(response.questions().get(0).correctAnswer()).isNull();
        assertThat(response.questions().get(0).explanation()).isNull();
    }

    @Test
    void startAttemptRejectsUnenrolledUser() {
        UUID outsiderId = UUID.randomUUID();
        when(courseApi.courseRolesOf(courseId, outsiderId)).thenReturn(CourseRoles.NONE);
        when(learningApi.isEnrolled(outsiderId, courseId)).thenReturn(false);

        assertThatThrownBy(() -> service.startAttempt(assessmentId, outsiderId))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo("ASSESSMENT_FORBIDDEN");
                });
        // Refused on permission alone: the assessment row was never locked.
        verify(assessments, never()).findByIdForUpdate(assessmentId);
    }

    @Test
    void startAttemptRejectsWhenMaxAttemptsReached() {
        when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(attempts.findFirstByAssessmentIdAndStudentIdAndStatusOrderByStartedAtDesc(
                assessmentId, studentId, AttemptStatus.IN_PROGRESS)).thenReturn(Optional.empty());
        when(attempts.countByAssessmentIdAndStudentIdAndOfflineSyncFalse(assessmentId, studentId)).thenReturn(1L);

        assertThatThrownBy(() -> service.startAttempt(assessmentId, studentId))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo("MAX_ATTEMPTS_EXCEEDED");
                });
    }

    @Test
    void submitAttemptRejectsWhenDeadlineExpired() {
        UUID attemptId = UUID.randomUUID();
        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setId(attemptId);
        attempt.setAssessmentId(assessmentId);
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.IN_PROGRESS);
        // 31 seconds late: beyond the 30 second grace period.
        attempt.setDeadlineAt(NOW.minusSeconds(31));

        when(attempts.findAssessmentIdById(attemptId)).thenReturn(Optional.of(assessmentId));
        when(attempts.findByIdForUpdate(attemptId)).thenReturn(Optional.of(attempt));
        when(attempts.findStudentIdById(attemptId)).thenReturn(Optional.of(studentId));
        when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of());

        assertThatThrownBy(() -> service.submitAttempt(attemptId, studentId, new SubmitAttemptRequest(List.of())))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getCode()).isEqualTo("ATTEMPT_EXPIRED");
                });
    }

    @Test
    void submitAttemptAutoGradesMcqAndLeavesEssayEarnedPointsNullUntilGraded() {
        UUID attemptId = UUID.randomUUID();
        UUID q1Id = UUID.randomUUID();
        UUID q2Id = UUID.randomUUID();

        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setId(attemptId);
        attempt.setAssessmentId(assessmentId);
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.IN_PROGRESS);

        AssessmentQuestionEntity q1 = mcqQuestion(q1Id, "Tomcat", new BigDecimal("5.00"));
        AssessmentQuestionEntity q2 = essayQuestion(q2Id, new BigDecimal("5.00"));

        when(attempts.findAssessmentIdById(attemptId)).thenReturn(Optional.of(assessmentId));
        when(attempts.findByIdForUpdate(attemptId)).thenReturn(Optional.of(attempt));
        when(attempts.findStudentIdById(attemptId)).thenReturn(Optional.of(studentId));
        when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q1, q2));
        // The rows the scorer stored (the repository is a mock, so they are listed here).
        AttemptAnswerEntity stored1 = new AttemptAnswerEntity();
        stored1.setQuestionId(q1Id);
        stored1.setAnswerText("tomcat");
        stored1.setEarnedPoints(new BigDecimal("5.00"));
        AttemptAnswerEntity stored2 = new AttemptAnswerEntity();
        stored2.setQuestionId(q2Id);
        stored2.setAnswerText("My essay response");
        when(answers.findByAttemptId(attemptId)).thenReturn(List.of(stored1, stored2));

        AttemptResultResponse result = service.submitAttempt(attemptId, studentId,
                new SubmitAttemptRequest(List.of(
                        new SubmitAttemptRequest.AnswerItem(q1Id, "tomcat"),
                        new SubmitAttemptRequest.AnswerItem(q2Id, "My essay response"))));

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.SUBMITTED);
        assertThat(attempt.getScore()).isEqualByComparingTo("5.00");
        // The score of the auto-graded part is visible at once; the essay is still ungraded and the key stays hidden.
        assertThat(result.status()).isEqualTo(AttemptStatus.SUBMITTED);
        assertThat(result.totalScore()).isEqualByComparingTo("5.00");
        assertThat(result.details().get(0).earnedPoints()).isEqualByComparingTo("5.00");
        assertThat(result.details().get(1).earnedPoints()).isNull();
        assertThat(result.details().get(1).instructorFeedback()).isNull();
        assertThat(result.details().get(0).correctAnswer()).isNull();
    }

    @Test
    void resultOfAnInProgressAttemptExposesNeitherTheKeyNorAnyScore() {
        UUID attemptId = UUID.randomUUID();
        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setId(attemptId);
        attempt.setAssessmentId(assessmentId);
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.IN_PROGRESS);
        attempt.setScore(new BigDecimal("3.00"));
        AssessmentQuestionEntity q = mcqQuestion(UUID.randomUUID(), "Tomcat", new BigDecimal("10.00"));
        q.setExplanation("because");

        when(attempts.findById(attemptId)).thenReturn(Optional.of(attempt));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q));
        when(answers.findByAttemptId(attemptId)).thenReturn(List.of());

        AttemptResultResponse result = service.getAttemptResult(attemptId, studentId);

        assertThat(result.status()).isEqualTo(AttemptStatus.IN_PROGRESS);
        assertThat(result.totalScore()).isNull();
        assertThat(result.details().get(0).correctAnswer()).isNull();
        assertThat(result.details().get(0).explanation()).isNull();
        assertThat(result.details().get(0).earnedPoints()).isNull();
    }

    @Test
    void studentCannotGradeOwnAttempt() {
        UUID attemptId = UUID.randomUUID();
        UUID q2Id = UUID.randomUUID();

        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setId(attemptId);
        attempt.setAssessmentId(assessmentId);
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.SUBMITTED);

        when(attempts.findAssessmentIdById(attemptId)).thenReturn(Optional.of(assessmentId));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));

        assertThatThrownBy(() -> service.gradeEssayQuestions(attemptId, studentId,
                new GradeEssayRequest(0L, List.of(new GradeEssayRequest.QuestionGrade(q2Id, BigDecimal.TEN, "Self grade")))))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo("ASSESSMENT_FORBIDDEN");
                });
        // Refused on permission alone: the attempt row lock was never requested.
        verify(attempts, never()).findByIdForGrading(attemptId);
    }

    @Test
    void teachingAssistantWithCanGradeCanGrade() {
        UUID attemptId = UUID.randomUUID();
        UUID q2Id = UUID.randomUUID();
        UUID taId = UUID.randomUUID();

        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setId(attemptId);
        attempt.setAssessmentId(assessmentId);
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.SUBMITTED);

        AssessmentQuestionEntity q2 = essayQuestion(q2Id, new BigDecimal("5.00"));
        AttemptAnswerEntity ans2 = new AttemptAnswerEntity();
        ans2.setQuestionId(q2Id);
        ans2.setAnswerText("Answer");
        ans2.setEarnedPoints(null);

        when(courseApi.courseRolesOf(courseId, taId)).thenReturn(CourseRoles.instructor(true));
        when(attempts.findAssessmentIdById(attemptId)).thenReturn(Optional.of(assessmentId));
        when(attempts.findByIdForGrading(attemptId)).thenReturn(Optional.of(attempt));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q2));
        when(answers.findByAttemptId(attemptId)).thenReturn(List.of(ans2));

        service.gradeEssayQuestions(attemptId, taId, new GradeEssayRequest(0L, List.of(
                new GradeEssayRequest.QuestionGrade(q2Id, new BigDecimal("4.00"), "Nice work"))));
        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.GRADED);
    }

    @Test
    void partialEssayGradingKeepsAttemptSubmittedUntilEveryEssayIsGraded() {
        UUID attemptId = UUID.randomUUID();
        UUID q2Id = UUID.randomUUID();
        UUID q3Id = UUID.randomUUID();

        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setId(attemptId);
        attempt.setAssessmentId(assessmentId);
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.SUBMITTED);

        AssessmentQuestionEntity q2 = essayQuestion(q2Id, new BigDecimal("5.00"));
        AssessmentQuestionEntity q3 = essayQuestion(q3Id, new BigDecimal("5.00"));

        AttemptAnswerEntity ans2 = new AttemptAnswerEntity();
        ans2.setQuestionId(q2Id);
        ans2.setEarnedPoints(null);

        AttemptAnswerEntity ans3 = new AttemptAnswerEntity();
        ans3.setQuestionId(q3Id);
        ans3.setEarnedPoints(null);

        when(attempts.findAssessmentIdById(attemptId)).thenReturn(Optional.of(assessmentId));
        when(attempts.findByIdForGrading(attemptId)).thenReturn(Optional.of(attempt));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q2, q3));
        when(answers.findByAttemptId(attemptId)).thenReturn(List.of(ans2, ans3));

        service.gradeEssayQuestions(attemptId, instructorId, new GradeEssayRequest(0L, List.of(
                new GradeEssayRequest.QuestionGrade(q2Id, new BigDecimal("4.00"), "Part 1 graded"))));

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.SUBMITTED);
        assertThat(attempt.getScore()).isEqualByComparingTo("4.00");
    }

    @Test
    void gradingTheLastEssayMakesTheAttemptGradedAndTheStudentSeesTheFullScoreAndFeedbackButNotTheKey() {
        UUID attemptId = UUID.randomUUID();
        UUID q1Id = UUID.randomUUID();
        UUID q2Id = UUID.randomUUID();

        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setId(attemptId);
        attempt.setAssessmentId(assessmentId);
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.SUBMITTED);
        attempt.setScore(new BigDecimal("5.00"));

        AssessmentQuestionEntity q1 = mcqQuestion(q1Id, "Tomcat", new BigDecimal("5.00"));
        AssessmentQuestionEntity q2 = essayQuestion(q2Id, new BigDecimal("5.00"));

        AttemptAnswerEntity ans1 = new AttemptAnswerEntity();
        ans1.setQuestionId(q1Id);
        ans1.setAnswerText("Tomcat");
        ans1.setEarnedPoints(new BigDecimal("5.00"));

        AttemptAnswerEntity ans2 = new AttemptAnswerEntity();
        ans2.setQuestionId(q2Id);
        ans2.setAnswerText("My essay");
        ans2.setEarnedPoints(null);

        when(attempts.findAssessmentIdById(attemptId)).thenReturn(Optional.of(assessmentId));
        when(attempts.findByIdForGrading(attemptId)).thenReturn(Optional.of(attempt));
        // The student's own read of the result goes through the plain lookup.
        when(attempts.findById(attemptId)).thenReturn(Optional.of(attempt));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q1, q2));
        when(answers.findByAttemptId(attemptId)).thenReturn(List.of(ans1, ans2));

        service.gradeEssayQuestions(attemptId, instructorId, new GradeEssayRequest(0L, List.of(
                new GradeEssayRequest.QuestionGrade(q2Id, new BigDecimal("4.50"), "Good explanation"))));

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.GRADED);
        assertThat(attempt.getScore()).isEqualByComparingTo("9.50");

        // No publication step exists any more: the student reads the result of the graded attempt at once.
        AttemptResultResponse finalResult = service.getAttemptResult(attemptId, studentId);
        assertThat(finalResult.status()).isEqualTo(AttemptStatus.GRADED);
        assertThat(finalResult.totalScore()).isEqualByComparingTo("9.50");
        assertThat(finalResult.details().get(0).earnedPoints()).isEqualByComparingTo("5.00");
        assertThat(finalResult.details().get(1).earnedPoints()).isEqualByComparingTo("4.50");
        assertThat(finalResult.details().get(1).instructorFeedback()).isEqualTo("Good explanation");
        // GRADED mode never shows the key or the explanation.
        assertThat(finalResult.details().get(0).correctAnswer()).isNull();
        assertThat(finalResult.details().get(0).explanation()).isNull();
    }

    @Test
    void gradeEssayRejectsScoreExceedingQuestionMaxPoints() {
        UUID attemptId = UUID.randomUUID();
        UUID q2Id = UUID.randomUUID();

        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setId(attemptId);
        attempt.setAssessmentId(assessmentId);
        attempt.setStatus(AttemptStatus.SUBMITTED);

        AssessmentQuestionEntity q2 = essayQuestion(q2Id, new BigDecimal("5.00"));

        when(attempts.findAssessmentIdById(attemptId)).thenReturn(Optional.of(assessmentId));
        when(attempts.findByIdForGrading(attemptId)).thenReturn(Optional.of(attempt));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q2));

        assertThatThrownBy(() -> service.gradeEssayQuestions(attemptId, instructorId, new GradeEssayRequest(0L, List.of(
                new GradeEssayRequest.QuestionGrade(q2Id, new BigDecimal("6.00"), "Too high")))))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getCode()).isEqualTo("SCORE_EXCEEDS_MAX");
                });
    }

    @Test
    void gradeEssayChecksPermissionBeforeTheAttemptLock() {
        UUID attemptId = UUID.randomUUID();

        when(attempts.findAssessmentIdById(attemptId)).thenReturn(Optional.of(assessmentId));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));

        // A caller without the grading right is refused (403) before the attempt row is locked, so it can never make a
        // legitimate grader fail with 409.
        assertThatThrownBy(() -> service.gradeEssayQuestions(attemptId, studentId, new GradeEssayRequest(0L, List.of(
                new GradeEssayRequest.QuestionGrade(UUID.randomUUID(), BigDecimal.ONE, null)))))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo("ASSESSMENT_FORBIDDEN");
                });

        verify(attempts, never()).findByIdForGrading(any());
    }

    @Test
    void gradeEssayGradesAnEssayAndLocksTheAttemptOnlyAfterThePermissionCheck() {
        // Normal path; the permission is read before the NOWAIT attempt lock is requested.
        UUID attemptId = UUID.randomUUID();
        UUID q2Id = UUID.randomUUID();

        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setId(attemptId);
        attempt.setAssessmentId(assessmentId);
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.SUBMITTED);

        AttemptAnswerEntity ans = new AttemptAnswerEntity();
        ans.setQuestionId(q2Id);
        ans.setAnswerText("Answer");

        when(attempts.findAssessmentIdById(attemptId)).thenReturn(Optional.of(assessmentId));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(attempts.findByIdForGrading(attemptId)).thenReturn(Optional.of(attempt));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId))
                .thenReturn(List.of(essayQuestion(q2Id, new BigDecimal("5.00"))));
        when(answers.findByAttemptId(attemptId)).thenReturn(List.of(ans));

        service.gradeEssayQuestions(attemptId, instructorId, new GradeEssayRequest(0L, List.of(
                new GradeEssayRequest.QuestionGrade(q2Id, new BigDecimal("4.00"), "Good"))));

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.GRADED);
        assertThat(attempt.getScore()).isEqualByComparingTo("4.00");
        assertThat(ans.getEarnedPoints()).isEqualByComparingTo("4.00");
        InOrder lockOrder = inOrder(courseApi, attempts);
        lockOrder.verify(courseApi).courseRolesOf(courseId, instructorId);
        lockOrder.verify(attempts).findByIdForGrading(attemptId);
    }

    @Test
    void gradeEssayRejectsAnOfflinePracticeAttemptAndKeepsItsScoreNull() {
        // Regression (B2): an offline practice record has no answer rows; grading it used to answer 200 and turn
        // its null score into 0.
        UUID attemptId = UUID.randomUUID();

        AssessmentAttemptEntity offline = new AssessmentAttemptEntity();
        offline.setId(attemptId);
        offline.setAssessmentId(assessmentId);
        offline.setStudentId(studentId);
        offline.setStatus(AttemptStatus.GRADED);
        offline.setOfflineSync(true);
        offline.setScore(null);

        when(attempts.findAssessmentIdById(attemptId)).thenReturn(Optional.of(assessmentId));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(attempts.findByIdForGrading(attemptId)).thenReturn(Optional.of(offline));

        assertThatThrownBy(() -> service.gradeEssayQuestions(attemptId, instructorId, new GradeEssayRequest(0L, List.of(
                new GradeEssayRequest.QuestionGrade(UUID.randomUUID(), BigDecimal.ONE, null)))))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getCode()).isEqualTo("ATTEMPT_NOT_GRADABLE");
                });

        assertThat(offline.getScore()).isNull();
        assertThat(offline.getStatus()).isEqualTo(AttemptStatus.GRADED);
        verify(answers, never()).save(any());
        verify(attempts, never()).save(any());
    }

    @Test
    void gradeEssayRegradesAnOnlineGradedAttempt() {
        // Regression: GRADED status alone must not block grading; only an offline record does.
        UUID attemptId = UUID.randomUUID();
        UUID q2Id = UUID.randomUUID();

        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setId(attemptId);
        attempt.setAssessmentId(assessmentId);
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.GRADED);
        attempt.setScore(new BigDecimal("2.00"));

        AttemptAnswerEntity ans = new AttemptAnswerEntity();
        ans.setQuestionId(q2Id);
        ans.setEarnedPoints(new BigDecimal("2.00"));

        when(attempts.findAssessmentIdById(attemptId)).thenReturn(Optional.of(assessmentId));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(attempts.findByIdForGrading(attemptId)).thenReturn(Optional.of(attempt));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId))
                .thenReturn(List.of(essayQuestion(q2Id, new BigDecimal("5.00"))));
        when(answers.findByAttemptId(attemptId)).thenReturn(List.of(ans));

        service.gradeEssayQuestions(attemptId, instructorId, new GradeEssayRequest(0L, List.of(
                new GradeEssayRequest.QuestionGrade(q2Id, new BigDecimal("5.00"), "Revised"))));

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.GRADED);
        assertThat(attempt.getScore()).isEqualByComparingTo("5.00");
    }

    private AssessmentAttemptEntity attemptOf(UUID attemptId, UUID owner, AttemptStatus status) {
        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setId(attemptId);
        attempt.setAssessmentId(assessmentId);
        attempt.setStudentId(owner);
        attempt.setStatus(status);
        return attempt;
    }

    @Test
    void aGradedMultipleChoiceAttemptShowsItsScoreAndPointsAtOnceWithoutTheKey() {
        UUID attemptId = UUID.randomUUID();
        UUID q1Id = UUID.randomUUID();
        AssessmentAttemptEntity attempt = attemptOf(attemptId, studentId, AttemptStatus.GRADED);
        attempt.setScore(new BigDecimal("5.00"));
        AssessmentQuestionEntity q1 = mcqQuestion(q1Id, "Tomcat", new BigDecimal("5.00"));
        q1.setExplanation("because");
        AttemptAnswerEntity stored = new AttemptAnswerEntity();
        stored.setQuestionId(q1Id);
        stored.setAnswerText("Tomcat");
        stored.setEarnedPoints(new BigDecimal("5.00"));
        when(attempts.findById(attemptId)).thenReturn(Optional.of(attempt));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q1));
        when(answers.findByAttemptId(attemptId)).thenReturn(List.of(stored));

        AttemptResultResponse result = service.getAttemptResult(attemptId, studentId);

        assertThat(result.status()).isEqualTo(AttemptStatus.GRADED);
        assertThat(result.totalScore()).isEqualByComparingTo("5.00");
        assertThat(result.details().get(0).earnedPoints()).isEqualByComparingTo("5.00");
        assertThat(result.details().get(0).studentAnswer()).isEqualTo("Tomcat");
        assertThat(result.details().get(0).correctAnswer()).isNull();
        assertThat(result.details().get(0).explanation()).isNull();
    }

    @Test
    void aSubmittedAttemptWithAnUngradedEssayStaysSubmittedAndShowsOnlyThePointsScoredSoFar() {
        UUID attemptId = UUID.randomUUID();
        UUID q1Id = UUID.randomUUID();
        UUID q2Id = UUID.randomUUID();
        AssessmentAttemptEntity attempt = attemptOf(attemptId, studentId, AttemptStatus.SUBMITTED);
        attempt.setScore(new BigDecimal("2.00"));
        AttemptAnswerEntity choice = new AttemptAnswerEntity();
        choice.setQuestionId(q1Id);
        choice.setEarnedPoints(new BigDecimal("2.00"));
        AttemptAnswerEntity essay = new AttemptAnswerEntity();
        essay.setQuestionId(q2Id);
        essay.setAnswerText("My essay");
        when(attempts.findById(attemptId)).thenReturn(Optional.of(attempt));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(
                mcqQuestion(q1Id, "Tomcat", new BigDecimal("2.00")), essayQuestion(q2Id, new BigDecimal("5.00"))));
        when(answers.findByAttemptId(attemptId)).thenReturn(List.of(choice, essay));

        AttemptResultResponse result = service.getAttemptResult(attemptId, studentId);

        // The status tells the client that grading is not finished; the essay has no points or feedback yet.
        assertThat(result.status()).isEqualTo(AttemptStatus.SUBMITTED);
        assertThat(result.totalScore()).isEqualByComparingTo("2.00");
        assertThat(result.details().get(0).earnedPoints()).isEqualByComparingTo("2.00");
        assertThat(result.details().get(1).earnedPoints()).isNull();
        assertThat(result.details().get(1).instructorFeedback()).isNull();
        assertThat(result.details().get(1).studentAnswer()).isEqualTo("My essay");
    }

    @Test
    void aPracticeResultStillShowsTheKeyAndTheExplanation() {
        UUID attemptId = UUID.randomUUID();
        UUID q1Id = UUID.randomUUID();
        gradedExam.setMode(AssessmentMode.PRACTICE);
        AssessmentAttemptEntity attempt = attemptOf(attemptId, studentId, AttemptStatus.GRADED);
        attempt.setScore(new BigDecimal("5.00"));
        AssessmentQuestionEntity q1 = mcqQuestion(q1Id, "Tomcat", new BigDecimal("5.00"));
        q1.setExplanation("because");
        AttemptAnswerEntity stored = new AttemptAnswerEntity();
        stored.setQuestionId(q1Id);
        stored.setEarnedPoints(new BigDecimal("5.00"));
        when(attempts.findById(attemptId)).thenReturn(Optional.of(attempt));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q1));
        when(answers.findByAttemptId(attemptId)).thenReturn(List.of(stored));

        AttemptResultResponse result = service.getAttemptResult(attemptId, studentId);

        assertThat(result.totalScore()).isEqualByComparingTo("5.00");
        assertThat(result.details().get(0).correctAnswer()).isEqualTo("Tomcat");
        assertThat(result.details().get(0).explanation()).isEqualTo("because");
    }

    @Test
    void aStudentCannotReadTheResultOfAnotherStudentsAttempt() {
        UUID attemptId = UUID.randomUUID();
        when(attempts.findById(attemptId)).thenReturn(Optional.of(attemptOf(attemptId, UUID.randomUUID(),
                AttemptStatus.GRADED)));

        assertThatThrownBy(() -> service.getAttemptResult(attemptId, studentId))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo("FORBIDDEN_ATTEMPT");
                });
        verify(answers, never()).findByAttemptId(any());
    }

    private static AssessmentQuestionEntity mcqQuestion(UUID id, String correctAnswer, BigDecimal points) {
        AssessmentQuestionEntity q = new AssessmentQuestionEntity();
        q.setId(id);
        q.setQuestionOrder(1);
        q.setQuestionType(QuestionType.MULTIPLE_CHOICE);
        q.setContent("Question 1");
        q.setCorrectAnswer(correctAnswer);
        q.setPoints(points);
        return q;
    }

    private static AssessmentQuestionEntity essayQuestion(UUID id, BigDecimal points) {
        AssessmentQuestionEntity q = new AssessmentQuestionEntity();
        q.setId(id);
        q.setQuestionOrder(2);
        q.setQuestionType(QuestionType.ESSAY);
        q.setContent("Question 2");
        q.setPoints(points);
        return q;
    }

    @Test
    void gradeEssayReportsAConcurrentGraderAsConcurrentUpdateInsteadOfAnUnmappedLockError() {
        UUID attemptId = UUID.randomUUID();
        // The attempt row is locked without waiting; when another grader holds it the database refuses at once.
        when(attempts.findAssessmentIdById(attemptId)).thenReturn(Optional.of(assessmentId));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(attempts.findByIdForGrading(attemptId))
                .thenThrow(new org.springframework.dao.CannotAcquireLockException("row is locked"));

        assertThatThrownBy(() -> service.gradeEssayQuestions(attemptId, instructorId, new GradeEssayRequest(0L, List.of(
                new GradeEssayRequest.QuestionGrade(UUID.randomUUID(), BigDecimal.ONE, null)))))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getCode()).isEqualTo("CONCURRENT_UPDATE");
                });
    }
}
