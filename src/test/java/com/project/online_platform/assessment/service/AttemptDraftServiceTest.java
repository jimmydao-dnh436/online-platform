package com.project.online_platform.assessment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import org.springframework.http.HttpStatus;

import com.project.online_platform.assessment.dto.DraftSavedResponse;
import com.project.online_platform.assessment.dto.SaveDraftRequest;
import com.project.online_platform.assessment.dto.SubmitAttemptRequest.AnswerItem;
import com.project.online_platform.assessment.model.AssessmentAttemptEntity;
import com.project.online_platform.assessment.model.AssessmentEntity;
import com.project.online_platform.assessment.model.AssessmentQuestionEntity;
import com.project.online_platform.assessment.model.AttemptStatus;
import com.project.online_platform.assessment.repository.AssessmentAttemptRepository;
import com.project.online_platform.assessment.repository.AssessmentQuestionRepository;
import com.project.online_platform.assessment.repository.AssessmentRepository;
import com.project.online_platform.course.CourseApi;
import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.shared.security.rbac.CourseRoles;
import com.project.online_platform.shared.security.rbac.RbacTestPolicies;

@ExtendWith(MockitoExtension.class)
class AttemptDraftServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");

    @Mock
    private AssessmentRepository assessments;
    @Mock
    private AssessmentQuestionRepository questions;
    @Mock
    private AssessmentAttemptRepository attempts;
    @Mock
    private CourseApi courseApi;
    @Mock
    private LearningApi learningApi;

    private AttemptDraftService service;
    private final UUID courseId = UUID.randomUUID();
    private final UUID assessmentId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID attemptId = UUID.randomUUID();
    private final UUID questionId = UUID.randomUUID();
    private AssessmentAttemptEntity attempt;

    @BeforeEach
    void setUp() {
        service = new AttemptDraftService(assessments, questions, attempts,
                new AssessmentAccess(courseApi, learningApi, RbacTestPolicies.seededPolicy()),
                new AttemptDeadlinePolicy(30), Clock.fixed(NOW, ZoneOffset.UTC));
        attempt = new AssessmentAttemptEntity();
        attempt.setId(attemptId);
        attempt.setAssessmentId(assessmentId);
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.IN_PROGRESS);
        AssessmentEntity assessment = new AssessmentEntity();
        assessment.setId(assessmentId);
        assessment.setCourseId(courseId);
        AssessmentQuestionEntity q = new AssessmentQuestionEntity();
        q.setId(questionId);
        lenient().when(attempts.findById(attemptId)).thenReturn(Optional.of(attempt));
        lenient().when(assessments.findById(assessmentId)).thenReturn(Optional.of(assessment));
        lenient().when(courseApi.courseRolesOf(courseId, studentId)).thenReturn(CourseRoles.NONE);
        lenient().when(learningApi.isEnrolled(studentId, courseId)).thenReturn(true);
        lenient().when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId))
                .thenReturn(List.of(q));
    }

    private SaveDraftRequest request(int revision, AnswerItem... items) {
        return new SaveDraftRequest(revision, List.of(items));
    }

    private ApiException failure(SaveDraftRequest request) {
        return (ApiException) catchThrowable(request);
    }

    private Throwable catchThrowable(SaveDraftRequest request) {
        return org.assertj.core.api.Assertions.catchThrowable(() -> service.save(attemptId, studentId, request));
    }

    @Test
    void aSavedDraftReturnsTheNextRevisionAndTheServerTime() {
        when(attempts.saveDraft(eq(attemptId), eq(4), any(), eq(NOW), eq(NOW.minusSeconds(30)))).thenReturn(1);

        DraftSavedResponse saved = service.save(attemptId, studentId, request(4, new AnswerItem(questionId, "x")));

        assertThat(saved.revision()).isEqualTo(5);
        assertThat(saved.savedAt()).isEqualTo(NOW);
    }

    @Test
    void aStaleRevisionIsReportedTogetherWithTheCurrentRevision() {
        when(attempts.saveDraft(any(), anyInt(), any(), any(), any())).thenReturn(0);

        ApiException e = failure(request(0, new AnswerItem(questionId, "x")));

        assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(e.getCode()).isEqualTo("DRAFT_REVISION_CONFLICT");
        assertThat(e.getProperties()).containsEntry("currentRevision", attempt.getDraftRevision());
    }

    @Test
    void aClosedOrExpiredAttemptExplainsWhyTheDraftWasRefused() {
        when(attempts.saveDraft(any(), anyInt(), any(), any(), any())).thenReturn(0);

        attempt.setStatus(AttemptStatus.SUBMITTED);
        assertThat(failure(request(0)).getCode()).isEqualTo("ATTEMPT_NOT_IN_PROGRESS");

        attempt.setStatus(AttemptStatus.IN_PROGRESS);
        attempt.setDeadlineAt(NOW.minusSeconds(31));
        assertThat(failure(request(0)).getCode()).isEqualTo("ATTEMPT_EXPIRED");
    }

    @Test
    void anotherStudentsAttemptAndInvalidQuestionsAreRefusedBeforeAnythingIsStored() {
        assertThatThrownBy(() -> service.save(attemptId, UUID.randomUUID(), request(0)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("FORBIDDEN_ATTEMPT"));
        assertThat(failure(request(0, new AnswerItem(UUID.randomUUID(), "x"))).getCode()).isEqualTo("INVALID_QUESTION");
        assertThat(failure(request(0, new AnswerItem(questionId, "a"), new AnswerItem(questionId, "b"))).getCode())
                .isEqualTo("DUPLICATE_QUESTION_ANSWER");
        verify(attempts, never()).saveDraft(any(), anyInt(), any(), any(), any());
    }

    @Test
    void aStoredDraftIsReadBackAsAMapAndNoDraftIsAnEmptyMap() {
        when(attempts.findDraftAnswersById(attemptId)).thenReturn(Optional.of("{\"" + questionId + "\":\"B\"}"));
        assertThat(service.load(attemptId)).isEqualTo(Map.of(questionId, "B"));

        when(attempts.findDraftAnswersById(attemptId)).thenReturn(Optional.empty());
        assertThat(service.load(attemptId)).isEmpty();
    }
}
