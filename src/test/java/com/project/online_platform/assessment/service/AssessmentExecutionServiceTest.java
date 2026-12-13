package com.project.online_platform.assessment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
        gradedExam.setGradesPublished(false);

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
        when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(courseApi.courseRolesOf(courseId, outsiderId)).thenReturn(CourseRoles.NONE);
        when(learningApi.isEnrolled(outsiderId, courseId)).thenReturn(false);

        assertThatThrownBy(() -> service.startAttempt(assessmentId, outsiderId))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo("ASSESSMENT_FORBIDDEN");
                });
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
    void startAttemptRejectsAfterGradesPublishedOnGradedExam() {
        gradedExam.setGradesPublished(true);
        when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(gradedExam));

        assertThatThrownBy(() -> service.startAttempt(assessmentId, studentId))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getCode()).isEqualTo("GRADES_ALREADY_PUBLISHED");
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
        when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q1, q2));
        when(answers.findByAttemptId(attemptId)).thenReturn(List.of());

        AttemptResultResponse result = service.submitAttempt(attemptId, studentId,
                new SubmitAttemptRequest(List.of(
                        new SubmitAttemptRequest.AnswerItem(q1Id, "tomcat"),
                        new SubmitAttemptRequest.AnswerItem(q2Id, "My essay response"))));

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.SUBMITTED);
        assertThat(attempt.getScore()).isEqualByComparingTo("5.00");
        assertThat(result.gradesPublished()).isFalse();
        assertThat(result.totalScore()).isNull();
        assertThat(result.details().get(0).correctAnswer()).isNull();
    }

    @Test
    void submitAttemptIsRefusedOnceGradesArePublishedAndScoresNothing() {
        UUID attemptId = UUID.randomUUID();
        gradedExam.setGradesPublished(true);
        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setId(attemptId);
        attempt.setAssessmentId(assessmentId);
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.IN_PROGRESS);

        when(attempts.findAssessmentIdById(attemptId)).thenReturn(Optional.of(assessmentId));
        when(attempts.findByIdForUpdate(attemptId)).thenReturn(Optional.of(attempt));
        when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of());

        assertThatThrownBy(() -> service.submitAttempt(attemptId, studentId, new SubmitAttemptRequest(List.of())))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getCode()).isEqualTo("GRADES_ALREADY_PUBLISHED");
                });
        verify(answers, never()).save(any());
        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.IN_PROGRESS);
    }

    @Test
    void resultOfAnInProgressAttemptHidesTheKeyEvenWhenGradesArePublished() {
        UUID attemptId = UUID.randomUUID();
        gradedExam.setGradesPublished(true);
        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setId(attemptId);
        attempt.setAssessmentId(assessmentId);
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.IN_PROGRESS);
        AssessmentQuestionEntity q = mcqQuestion(UUID.randomUUID(), "Tomcat", new BigDecimal("10.00"));
        q.setExplanation("because");

        when(attempts.findById(attemptId)).thenReturn(Optional.of(attempt));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q));
        when(answers.findByAttemptId(attemptId)).thenReturn(List.of());

        AttemptResultResponse result = service.getAttemptResult(attemptId, studentId);

        assertThat(result.gradesPublished()).isFalse();
        assertThat(result.details().get(0).correctAnswer()).isNull();
        assertThat(result.details().get(0).explanation()).isNull();
    }

    @Test
    void studentCannotGradeOwnAttemptOrPublishGrades() {
        UUID attemptId = UUID.randomUUID();
        UUID q2Id = UUID.randomUUID();

        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setId(attemptId);
        attempt.setAssessmentId(assessmentId);
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.SUBMITTED);

        when(attempts.findAssessmentIdById(attemptId)).thenReturn(Optional.of(assessmentId));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(gradedExam));

        assertThatThrownBy(() -> service.gradeEssayQuestions(attemptId, studentId,
                new GradeEssayRequest(List.of(new GradeEssayRequest.QuestionGrade(q2Id, BigDecimal.TEN, "Self grade")))))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo("ASSESSMENT_FORBIDDEN");
                });
        // Refused on permission alone: the attempt row lock was never requested.
        verify(attempts, never()).findByIdForGrading(attemptId);

        assertThatThrownBy(() -> service.publishGrades(assessmentId, studentId))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo("ASSESSMENT_FORBIDDEN");
                });
    }

    @Test
    void teachingAssistantWithCanGradeCanGradeButCannotPublishGrades() {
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
        when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q2));
        when(answers.findByAttemptId(attemptId)).thenReturn(List.of(ans2));

        service.gradeEssayQuestions(attemptId, taId, new GradeEssayRequest(List.of(
                new GradeEssayRequest.QuestionGrade(q2Id, new BigDecimal("4.00"), "Nice work"))));
        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.GRADED);

        assertThatThrownBy(() -> service.publishGrades(assessmentId, taId))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo("ASSESSMENT_FORBIDDEN");
                });
    }

    @Test
    void partialEssayGradingKeepsAttemptSubmittedAndBlocksPublishGrades() {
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
        when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q2, q3));
        when(answers.findByAttemptId(attemptId)).thenReturn(List.of(ans2, ans3));

        service.gradeEssayQuestions(attemptId, instructorId, new GradeEssayRequest(List.of(
                new GradeEssayRequest.QuestionGrade(q2Id, new BigDecimal("4.00"), "Part 1 graded"))));

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.SUBMITTED);
        assertThat(attempt.getScore()).isEqualByComparingTo("4.00");

        when(attempts.existsByAssessmentIdAndStatus(assessmentId, AttemptStatus.SUBMITTED)).thenReturn(true);
        assertThatThrownBy(() -> service.publishGrades(assessmentId, instructorId))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getCode()).isEqualTo("UNGRADED_ATTEMPTS_REMAIN");
                });
    }

    @Test
    void gradeEssayAndPublishGradesRevealsFullScoreAndFeedback() {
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
        when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q1, q2));
        when(answers.findByAttemptId(attemptId)).thenReturn(List.of(ans1, ans2));

        service.gradeEssayQuestions(attemptId, instructorId, new GradeEssayRequest(List.of(
                new GradeEssayRequest.QuestionGrade(q2Id, new BigDecimal("4.50"), "Good explanation"))));

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.GRADED);
        assertThat(attempt.getScore()).isEqualByComparingTo("9.50");

        when(attempts.existsByAssessmentIdAndStatus(assessmentId, AttemptStatus.SUBMITTED)).thenReturn(false);
        service.publishGrades(assessmentId, instructorId);
        assertThat(gradedExam.isGradesPublished()).isTrue();

        AttemptResultResponse finalResult = service.getAttemptResult(attemptId, studentId);
        assertThat(finalResult.gradesPublished()).isTrue();
        assertThat(finalResult.totalScore()).isEqualByComparingTo("9.50");
        assertThat(finalResult.details().get(0).correctAnswer()).isEqualTo("Tomcat");
        assertThat(finalResult.details().get(1).instructorFeedback()).isEqualTo("Good explanation");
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

        assertThatThrownBy(() -> service.gradeEssayQuestions(attemptId, instructorId, new GradeEssayRequest(List.of(
                new GradeEssayRequest.QuestionGrade(q2Id, new BigDecimal("6.00"), "Too high")))))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getCode()).isEqualTo("SCORE_EXCEEDS_MAX");
                });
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

        assertThatThrownBy(() -> service.gradeEssayQuestions(attemptId, instructorId, new GradeEssayRequest(List.of(
                new GradeEssayRequest.QuestionGrade(UUID.randomUUID(), BigDecimal.ONE, null)))))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getCode()).isEqualTo("CONCURRENT_UPDATE");
                });
    }
}
