package com.project.online_platform.assessment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.project.online_platform.assessment.OfflinePracticeOutcome;
import com.project.online_platform.assessment.PracticePackageView;
import com.project.online_platform.assessment.model.AssessmentAttemptEntity;
import com.project.online_platform.assessment.model.AssessmentEntity;
import com.project.online_platform.assessment.model.AssessmentMode;
import com.project.online_platform.assessment.model.AssessmentQuestionEntity;
import com.project.online_platform.assessment.model.AssessmentStatus;
import com.project.online_platform.assessment.model.AttemptStatus;
import com.project.online_platform.assessment.model.QuestionType;
import com.project.online_platform.assessment.repository.AssessmentAttemptRepository;
import com.project.online_platform.assessment.repository.AssessmentQuestionRepository;
import com.project.online_platform.assessment.repository.AssessmentRepository;
import com.project.online_platform.course.CourseApi;
import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.shared.error.ApiException;

@ExtendWith(MockitoExtension.class)
class AssessmentApiAdapterTest {

    @Mock
    private AssessmentRepository assessments;
    @Mock
    private AssessmentQuestionRepository questions;
    @Mock
    private AssessmentAttemptRepository attempts;
    @Mock
    private LearningApi learningApi;
    @Mock
    private CourseApi courseApi;

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");

    private AssessmentApiAdapter adapter;

    private UUID studentId;
    private UUID courseId;

    @BeforeEach
    void setUp() {
        adapter = new AssessmentApiAdapter(assessments, questions, attempts, learningApi, courseApi,
                Clock.fixed(NOW, ZoneOffset.UTC));
        studentId = UUID.randomUUID();
        courseId = UUID.randomUUID();
        lenient().when(courseApi.isAvailableToLearners(courseId)).thenReturn(true);
    }

    @Test
    void getPracticePackageReturnsQuestionsWithAnswersForEnrolledStudent() {
        UUID assessmentId = UUID.randomUUID();
        AssessmentEntity assessment = assessment(assessmentId, AssessmentMode.PRACTICE, AssessmentStatus.PUBLISHED);
        AssessmentQuestionEntity q = new AssessmentQuestionEntity();
        q.setId(UUID.randomUUID());
        q.setAssessmentId(assessmentId);
        q.setQuestionOrder(1);
        q.setQuestionType(QuestionType.MULTIPLE_CHOICE);
        q.setContent("2 + 2 = ?");
        q.setOptionsJson("[\"3\",\"4\"]");
        q.setCorrectAnswer("4");
        q.setExplanation("Basic math");
        q.setPoints(BigDecimal.TEN);

        when(assessments.findById(assessmentId)).thenReturn(Optional.of(assessment));
        when(learningApi.isEnrolled(studentId, courseId)).thenReturn(true);
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q));

        PracticePackageView view = adapter.getPracticePackage(studentId, assessmentId);

        assertThat(view.id()).isEqualTo(assessmentId);
        assertThat(view.mode()).isEqualTo("PRACTICE");
        assertThat(view.questions()).hasSize(1);
        assertThat(view.questions().get(0).correctAnswer()).isEqualTo("4");
    }

    @Test
    void getPracticePackageForbidsUnenrolledUserAndGradedAssessment() {
        UUID assessmentId = UUID.randomUUID();
        AssessmentEntity graded = assessment(assessmentId, AssessmentMode.GRADED, AssessmentStatus.PUBLISHED);
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(graded));
        when(learningApi.isEnrolled(studentId, courseId)).thenReturn(false);

        assertThatThrownBy(() -> adapter.getPracticePackage(studentId, assessmentId))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo("NOT_ENROLLED");
                });

        when(learningApi.isEnrolled(studentId, courseId)).thenReturn(true);
        assertThatThrownBy(() -> adapter.getPracticePackage(studentId, assessmentId))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo("OFFLINE_GRADED_DOWNLOAD_FORBIDDEN");
                });
        verifyNoInteractions(questions);
    }

    @Test
    void recordOfflinePracticeDeduplicatesByLocalAttemptIdAndDoesNotTrustClientScore() {
        UUID practiceId = UUID.randomUUID();
        UUID localAttemptId = UUID.randomUUID();
        AssessmentEntity practice = assessment(practiceId, AssessmentMode.PRACTICE, AssessmentStatus.PUBLISHED);
        Instant start = Instant.parse("2026-12-03T10:00:00Z");
        Instant end = Instant.parse("2026-12-03T10:05:00Z");

        when(attempts.findByStudentIdAndLocalAttemptId(studentId, localAttemptId)).thenReturn(Optional.empty());
        when(assessments.findById(practiceId)).thenReturn(Optional.of(practice));
        when(learningApi.isEnrolled(studentId, courseId)).thenReturn(true);
        when(attempts.save(any(AssessmentAttemptEntity.class))).thenAnswer(inv -> {
            AssessmentAttemptEntity a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });

        OfflinePracticeOutcome first = adapter.recordOfflinePractice(
                studentId, practiceId, localAttemptId, BigDecimal.valueOf(9.0), start, end);

        assertThat(first.duplicate()).isFalse();
        assertThat(first.rejectionCode()).isNull();
        assertThat(first.attemptId()).isNotNull();

        ArgumentCaptor<AssessmentAttemptEntity> captor = ArgumentCaptor.forClass(AssessmentAttemptEntity.class);
        verify(attempts).save(captor.capture());
        AssessmentAttemptEntity saved = captor.getValue();
        assertThat(saved.isOfflineSync()).isTrue();
        assertThat(saved.getLocalAttemptId()).isEqualTo(localAttemptId);
        assertThat(saved.getStatus()).isEqualTo(AttemptStatus.GRADED);
        assertThat(saved.getScore()).isNull();

        when(attempts.findByStudentIdAndLocalAttemptId(studentId, localAttemptId)).thenReturn(Optional.of(saved));
        OfflinePracticeOutcome second = adapter.recordOfflinePractice(
                studentId, practiceId, localAttemptId, BigDecimal.valueOf(9.0), start, end);
        assertThat(second.duplicate()).isTrue();
        assertThat(second.attemptId()).isEqualTo(first.attemptId());
    }

    @Test
    void recordOfflinePracticeRejectsAnItemWithoutLocalAttemptIdBeforeTouchingAnyRepository() {
        OfflinePracticeOutcome outcome = adapter.recordOfflinePractice(
                studentId, UUID.randomUUID(), null, BigDecimal.TEN,
                Instant.parse("2026-12-03T10:00:00Z"), Instant.parse("2026-12-03T10:10:00Z"));

        assertThat(outcome.rejectionCode()).isEqualTo("LOCAL_ATTEMPT_ID_REQUIRED");
        verifyNoInteractions(attempts, assessments);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "2026-12-03T10:00:00Z, 2026-12-03T12:05:01Z, TIMESTAMP_IN_FUTURE",
            "2026-12-03T12:05:01Z, 2026-12-03T12:06:00Z, TIMESTAMP_IN_FUTURE",
            "2026-12-03T10:00:00Z, 2026-12-03T12:05:00Z, ",
            "2026-12-03T10:00:00Z, 2026-12-03T10:00:00Z, " })
    void recordOfflinePracticeBoundsClientTimestampsByFiveMinutesOfClockDrift(
            Instant startedAt, Instant completedAt, String expectedCode) {
        UUID practiceId = UUID.randomUUID();
        when(assessments.findById(practiceId)).thenReturn(Optional.of(
                assessment(practiceId, AssessmentMode.PRACTICE, AssessmentStatus.PUBLISHED)));
        when(learningApi.isEnrolled(studentId, courseId)).thenReturn(true);
        when(attempts.findByStudentIdAndLocalAttemptId(any(), any())).thenReturn(Optional.empty());
        lenient().when(attempts.save(any())).thenAnswer(inv -> {
            AssessmentAttemptEntity a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });

        OfflinePracticeOutcome outcome = adapter.recordOfflinePractice(
                studentId, practiceId, UUID.randomUUID(), null, startedAt, completedAt);

        assertThat(outcome.rejectionCode()).isEqualTo(expectedCode);
    }

    @Test
    void recordOfflinePracticeRejectsGradedAssessment() {
        UUID gradedId = UUID.randomUUID();
        AssessmentEntity graded = assessment(gradedId, AssessmentMode.GRADED, AssessmentStatus.PUBLISHED);
        when(assessments.findById(gradedId)).thenReturn(Optional.of(graded));

        OfflinePracticeOutcome outcome = adapter.recordOfflinePractice(
                studentId, gradedId, UUID.randomUUID(), BigDecimal.TEN,
                Instant.parse("2026-12-03T10:00:00Z"),
                Instant.parse("2026-12-03T10:10:00Z"));

        assertThat(outcome.rejectionCode()).isEqualTo("OFFLINE_GRADED_SUBMISSION_FORBIDDEN");
        verify(attempts, never()).save(any());
    }

    private AssessmentEntity assessment(UUID id, AssessmentMode mode, AssessmentStatus status) {
        AssessmentEntity entity = new AssessmentEntity();
        entity.setId(id);
        entity.setCourseId(courseId);
        entity.setTitle("Sample Assessment");
        entity.setMode(mode);
        entity.setStatus(status);
        entity.setTotalPoints(BigDecimal.TEN);
        return entity;
    }
}