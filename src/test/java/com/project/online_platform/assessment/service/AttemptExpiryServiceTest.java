package com.project.online_platform.assessment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;

import com.project.online_platform.assessment.model.AssessmentAttemptEntity;
import com.project.online_platform.assessment.model.AssessmentEntity;
import com.project.online_platform.assessment.model.AssessmentMode;
import com.project.online_platform.assessment.model.AssessmentQuestionEntity;
import com.project.online_platform.assessment.model.AttemptStatus;
import com.project.online_platform.assessment.model.QuestionType;
import com.project.online_platform.assessment.repository.AssessmentAttemptRepository;
import com.project.online_platform.assessment.repository.AssessmentQuestionRepository;
import com.project.online_platform.assessment.repository.AssessmentRepository;
import com.project.online_platform.assessment.repository.AttemptAnswerRepository;

@ExtendWith(MockitoExtension.class)
class AttemptExpiryServiceTest {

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
    private AttemptDraftService drafts;
    @Mock
    private PlatformTransactionManager transactions;

    private AttemptExpiryService service;
    private AssessmentEntity assessment;
    private AssessmentAttemptEntity attempt;
    private final UUID questionId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new AttemptExpiryService(assessments, questions, attempts, new AttemptScorer(answers, attempts),
                drafts, new AttemptDeadlinePolicy(30), transactions, Clock.fixed(NOW, ZoneOffset.UTC), true);
        assessment = new AssessmentEntity();
        assessment.setId(UUID.randomUUID());
        assessment.setMode(AssessmentMode.GRADED);
        attempt = new AssessmentAttemptEntity();
        attempt.setId(UUID.randomUUID());
        attempt.setAssessmentId(assessment.getId());
        attempt.setStatus(AttemptStatus.IN_PROGRESS);
        attempt.setDeadlineAt(NOW.minusSeconds(120));
        AssessmentQuestionEntity q = new AssessmentQuestionEntity();
        q.setId(questionId);
        q.setQuestionType(QuestionType.MULTIPLE_CHOICE);
        q.setCorrectAnswer("A");
        q.setPoints(new BigDecimal("2.00"));
        when(attempts.findExpiredOpenIds(any(), anyInt()))
                .thenReturn(List.of(attempt.getId())).thenReturn(List.of());
        when(attempts.findAssessmentIdById(attempt.getId())).thenReturn(Optional.of(assessment.getId()));
        when(assessments.findByIdForUpdate(assessment.getId())).thenReturn(Optional.of(assessment));
        when(attempts.findByIdForUpdate(attempt.getId())).thenReturn(Optional.of(attempt));
        org.mockito.Mockito.lenient().when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessment.getId()))
                .thenReturn(List.of(q));
        org.mockito.Mockito.lenient().when(drafts.load(attempt.getId())).thenReturn(Map.of(questionId, "a"));
    }

    @Test
    void anExpiredAttemptIsGradedFromItsDraftAndMarkedAutoSubmittedAtItsDeadline() {
        int closed = service.scan();

        assertThat(closed).isEqualTo(1);
        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.GRADED);
        assertThat(attempt.getScore()).isEqualByComparingTo("2.00");
        assertThat(attempt.isAutoSubmitted()).isTrue();
        assertThat(attempt.getSubmittedAt()).isEqualTo(NOW.minusSeconds(120));
    }

    @Test
    void anAttemptThatAnotherRequestAlreadyClosedIsSkippedWithoutWritingAnything() {
        attempt.setStatus(AttemptStatus.SUBMITTED);

        assertThat(service.scan()).isZero();
        verify(answers, never()).save(any());
    }

    @Test
    void anAttemptStillInsideTheGracePeriodIsSkippedEvenIfTheCandidateQueryReturnedIt() {
        attempt.setDeadlineAt(NOW.minusSeconds(10));

        assertThat(service.scan()).isZero();
        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.IN_PROGRESS);
    }

    @Test
    void anExpiredAttemptOfAGradedAssessmentIsClosedLikeAnyOther() {
        // There is no "published grades" exception any more: every assessment's expired attempts are closed.
        assessment.setMode(AssessmentMode.GRADED);

        assertThat(service.scan()).isEqualTo(1);
        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.GRADED);
    }

    @Test
    void anExpiredAttemptOfAPracticeAssessmentIsClosedToo() {
        assessment.setMode(AssessmentMode.PRACTICE);

        assertThat(service.scan()).isEqualTo(1);
        assertThat(attempt.isAutoSubmitted()).isTrue();
    }
}
