package com.project.online_platform.assessment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.project.online_platform.assessment.dto.AttemptDetailResponse;
import com.project.online_platform.assessment.dto.SubmitAttemptRequest;
import com.project.online_platform.assessment.dto.SubmitAttemptRequest.AnswerItem;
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
import com.project.online_platform.shared.security.rbac.CourseRoles;
import com.project.online_platform.shared.security.rbac.RbacTestPolicies;
import com.project.online_platform.user.UserApi;

/** Draft fallback, grace period, resume and start/resume behaviour of {@link AssessmentExecutionService}. */
@ExtendWith(MockitoExtension.class)
class AssessmentExecutionDraftAndGraceTest {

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
    private final UUID courseId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private AssessmentEntity exam;
    private AssessmentAttemptEntity attempt;
    private AssessmentQuestionEntity choice;
    private AssessmentQuestionEntity essay;

    @BeforeEach
    void setUp() {
        service = new AssessmentExecutionService(assessments, questions, attempts, answers, courseApi, learningApi,
                userApi,
                RbacTestPolicies.seededPolicy(), new AttemptScorer(answers, attempts), drafts,
                new AttemptDeadlinePolicy(30), Clock.fixed(NOW, ZoneOffset.UTC));
        exam = new AssessmentEntity();
        exam.setId(UUID.randomUUID());
        exam.setCourseId(courseId);
        exam.setMode(AssessmentMode.GRADED);
        exam.setStatus(AssessmentStatus.PUBLISHED);
        exam.setTotalPoints(BigDecimal.TEN);
        attempt = new AssessmentAttemptEntity();
        attempt.setId(UUID.randomUUID());
        attempt.setAssessmentId(exam.getId());
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.IN_PROGRESS);
        choice = question(1, QuestionType.MULTIPLE_CHOICE, "5.00");
        choice.setCorrectAnswer("A");
        essay = question(2, QuestionType.ESSAY, "5.00");
        lenient().when(courseApi.courseRolesOf(courseId, studentId)).thenReturn(CourseRoles.NONE);
        lenient().when(learningApi.isEnrolled(studentId, courseId)).thenReturn(true);
        lenient().when(assessments.findById(exam.getId())).thenReturn(Optional.of(exam));
        lenient().when(assessments.findByIdForUpdate(exam.getId())).thenReturn(Optional.of(exam));
        lenient().when(assessments.findCourseIdById(exam.getId())).thenReturn(Optional.of(courseId));
        lenient().when(attempts.findStudentIdById(attempt.getId())).thenReturn(Optional.of(studentId));
        lenient().when(attempts.findById(attempt.getId())).thenReturn(Optional.of(attempt));
        lenient().when(attempts.findByIdForUpdate(attempt.getId())).thenReturn(Optional.of(attempt));
        lenient().when(attempts.findAssessmentIdById(attempt.getId())).thenReturn(Optional.of(exam.getId()));
        lenient().when(questions.findByAssessmentIdOrderByQuestionOrderAsc(exam.getId()))
                .thenReturn(List.of(choice, essay));
    }

    private static AssessmentQuestionEntity question(int order, QuestionType type, String points) {
        AssessmentQuestionEntity q = new AssessmentQuestionEntity();
        q.setId(UUID.randomUUID());
        q.setQuestionOrder(order);
        q.setQuestionType(type);
        q.setPoints(new BigDecimal(points));
        return q;
    }

    private Map<String, String> storedAnswers() {
        ArgumentCaptor<AttemptAnswerEntity> saved = ArgumentCaptor.forClass(AttemptAnswerEntity.class);
        verify(answers, org.mockito.Mockito.times(2)).save(saved.capture());
        return Map.of("choice", saved.getAllValues().get(0).getAnswerText(),
                "essay", saved.getAllValues().get(1).getAnswerText());
    }

    @Test
    void aSubmitWithinTheGracePeriodAfterTheDeadlineIsAccepted() {
        attempt.setDeadlineAt(NOW.minusSeconds(30));

        service.submitAttempt(attempt.getId(), studentId, new SubmitAttemptRequest(List.of()));

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.SUBMITTED);
        assertThat(attempt.getSubmittedAt()).isEqualTo(NOW);
    }

    @Test
    void theDraftFillsQuestionsTheRequestLeavesOutAndTheRequestWinsWhereItAnswers() {
        when(drafts.load(attempt.getId())).thenReturn(Map.of(choice.getId(), "B", essay.getId(), "draft essay"));

        service.submitAttempt(attempt.getId(), studentId,
                new SubmitAttemptRequest(List.of(new AnswerItem(choice.getId(), "A"))));

        assertThat(storedAnswers()).containsEntry("choice", "A").containsEntry("essay", "draft essay");
        assertThat(attempt.getScore()).isEqualByComparingTo("5.00");
    }

    @Test
    void resumingAnOpenAttemptReturnsTheDraftAsSavedAnswersTogetherWithItsRevision() {
        when(drafts.load(attempt.getId())).thenReturn(Map.of(choice.getId(), "B"));
        when(answers.findByAttemptId(attempt.getId())).thenReturn(List.of());

        AttemptDetailResponse detail = service.getAttemptForResume(attempt.getId(), studentId);

        assertThat(detail.questions().get(0).savedAnswer()).isEqualTo("B");
        assertThat(detail.questions().get(1).savedAnswer()).isNull();
        assertThat(detail.draftRevision()).isEqualTo(attempt.getDraftRevision());
    }

    @Test
    void startingWhileAnAttemptIsOpenResumesItAndReportsThatNothingWasCreated() {
        when(attempts.findFirstByAssessmentIdAndStudentIdAndStatusOrderByStartedAtDesc(exam.getId(), studentId,
                AttemptStatus.IN_PROGRESS)).thenReturn(Optional.of(attempt));

        StartAttemptResult result = service.startAttempt(exam.getId(), studentId);

        assertThat(result.created()).isFalse();
        assertThat(result.attempt().attemptId()).isEqualTo(attempt.getId());
    }

    @Test
    void theGradingListPutsAttemptsWithoutASubmissionTimeLast() {
        UUID graderId = UUID.randomUUID();
        when(courseApi.courseRolesOf(courseId, graderId)).thenReturn(CourseRoles.courseAdmin());
        when(attempts.findByAssessmentId(any(), any(Pageable.class))).thenReturn(Page.empty());

        service.listAttemptsForGrading(exam.getId(), graderId, null, 0, 20);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(attempts).findByAssessmentId(any(), pageable.capture());
        Sort.Order submitted = pageable.getValue().getSort().getOrderFor("submittedAt");
        assertThat(submitted.getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(submitted.getNullHandling()).isEqualTo(Sort.NullHandling.NULLS_LAST);
    }

    @Test
    void aSubmitThatArrivedInTimeIsAcceptedHoweverLongItWaitedForTheRowLocks() {
        attempt.setDeadlineAt(NOW.minusSeconds(10));
        AtomicReference<Instant> time = new AtomicReference<>(NOW);
        Clock movingClock = mock(Clock.class);
        when(movingClock.instant()).thenAnswer(call -> time.get());
        service = new AssessmentExecutionService(assessments, questions, attempts, answers, courseApi, learningApi,
                userApi,
                RbacTestPolicies.seededPolicy(), new AttemptScorer(answers, attempts), drafts,
                new AttemptDeadlinePolicy(30), movingClock);
        // Waiting for the lock takes a minute, well past the grace period.
        when(assessments.findByIdForUpdate(exam.getId())).thenAnswer(call -> {
            time.set(NOW.plusSeconds(60));
            return Optional.of(exam);
        });

        service.submitAttempt(attempt.getId(), studentId, new SubmitAttemptRequest(List.of()));

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.SUBMITTED);
        assertThat(attempt.getSubmittedAt()).isEqualTo(NOW);
    }
}
