package com.project.online_platform.offline.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.project.online_platform.assessment.dto.AssessmentResponse;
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
import com.project.online_platform.offline.dto.OfflineSyncRequest;
import com.project.online_platform.offline.dto.OfflineSyncResponse;
import com.project.online_platform.pkg.exception.ApiException;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class OfflineGuardServiceTest {

    @Mock
    private UserRepository users;
    @Mock
    private AssessmentRepository assessments;
    @Mock
    private AssessmentQuestionRepository questions;
    @Mock
    private AssessmentAttemptRepository attempts;

    @InjectMocks
    private OfflineGuardService service;

    private UUID userId;
    private UserEntity activeUser;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        activeUser = new UserEntity();
        activeUser.setId(userId);
        activeUser.setStatus(AccountStatus.ACTIVE);
    }

    @Test
    void getPracticePackageReturnsQuestionsWithAnswersForPublishedPracticeAssessment() {
        UUID assessmentId = UUID.randomUUID();
        AssessmentEntity assessment = assessment(assessmentId, AssessmentMode.PRACTICE, AssessmentStatus.PUBLISHED);
        AssessmentQuestionEntity q = new AssessmentQuestionEntity();
        q.setId(UUID.randomUUID());
        q.setAssessmentId(assessmentId);
        q.setQuestionOrder(1);
        q.setQuestionType(QuestionType.MULTIPLE_CHOICE);
        q.setContent("2 + 2 = ?");
        q.setCorrectAnswer("4");
        q.setExplanation("Basic math");
        q.setPoints(BigDecimal.TEN);

        when(users.findById(userId)).thenReturn(Optional.of(activeUser));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(assessment));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q));

        AssessmentResponse result = service.getPracticePackage(userId, assessmentId);

        assertThat(result.id()).isEqualTo(assessmentId);
        assertThat(result.questions()).hasSize(1);
        assertThat(result.questions().get(0).correctAnswer()).isEqualTo("4");
        assertThat(result.questions().get(0).explanation()).isEqualTo("Basic math");
    }

    @Test
    void getPracticePackageForbidsGradedAssessments() {
        UUID assessmentId = UUID.randomUUID();
        AssessmentEntity graded = assessment(assessmentId, AssessmentMode.GRADED, AssessmentStatus.PUBLISHED);

        when(users.findById(userId)).thenReturn(Optional.of(activeUser));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(graded));

        assertThatThrownBy(() -> service.getPracticePackage(userId, assessmentId))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo("OFFLINE_GRADED_DOWNLOAD_FORBIDDEN");
                });
        verifyNoInteractions(questions);
    }

    @Test
    void syncOfflineAttemptsSavesPracticeItemsWithOfflineFlag() {
        UUID practiceId = UUID.randomUUID();
        AssessmentEntity practice = assessment(practiceId, AssessmentMode.PRACTICE, AssessmentStatus.PUBLISHED);
        Instant start = Instant.parse("2026-12-03T10:00:00Z");
        Instant end = Instant.parse("2026-12-03T10:05:00Z");

        when(users.findById(userId)).thenReturn(Optional.of(activeUser));
        when(assessments.findById(practiceId)).thenReturn(Optional.of(practice));
        when(attempts.save(any(AssessmentAttemptEntity.class))).thenAnswer(inv -> {
            AssessmentAttemptEntity a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });

        OfflineSyncRequest request = new OfflineSyncRequest(List.of(
                new OfflineSyncRequest.SyncItem(practiceId, BigDecimal.valueOf(8.5), start, end)));

        OfflineSyncResponse response = service.syncOfflineAttempts(userId, request);

        assertThat(response.syncedCount()).isEqualTo(1);
        assertThat(response.syncedAttemptIds()).hasSize(1);

        ArgumentCaptor<AssessmentAttemptEntity> captor = ArgumentCaptor.forClass(AssessmentAttemptEntity.class);
        verify(attempts).save(captor.capture());
        AssessmentAttemptEntity saved = captor.getValue();
        assertThat(saved.isOfflineSync()).isTrue();
        assertThat(saved.getStatus()).isEqualTo(AttemptStatus.GRADED);
        assertThat(saved.getScore()).isEqualByComparingTo("8.5");
        assertThat(saved.getSubmittedAt()).isEqualTo(end);
    }

    @Test
    void syncOfflineAttemptsBlocksGradedSubmissions() {
        UUID gradedId = UUID.randomUUID();
        AssessmentEntity graded = assessment(gradedId, AssessmentMode.GRADED, AssessmentStatus.PUBLISHED);

        when(users.findById(userId)).thenReturn(Optional.of(activeUser));
        when(assessments.findById(gradedId)).thenReturn(Optional.of(graded));

        OfflineSyncRequest request = new OfflineSyncRequest(List.of(
                new OfflineSyncRequest.SyncItem(gradedId, BigDecimal.TEN,
                        Instant.parse("2026-12-03T10:00:00Z"),
                        Instant.parse("2026-12-03T10:10:00Z"))));

        assertThatThrownBy(() -> service.syncOfflineAttempts(userId, request))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo("OFFLINE_GRADED_SUBMISSION_FORBIDDEN");
                });
        verify(attempts, never()).save(any());
    }

    @Test
    void syncOfflineAttemptsRejectsLockedAccount() {
        activeUser.setStatus(AccountStatus.LOCKED);
        when(users.findById(userId)).thenReturn(Optional.of(activeUser));

        OfflineSyncRequest request = new OfflineSyncRequest(List.of(
                new OfflineSyncRequest.SyncItem(UUID.randomUUID(), BigDecimal.TEN,
                        Instant.now(), Instant.now())));

        assertThatThrownBy(() -> service.syncOfflineAttempts(userId, request))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo("ACCOUNT_LOCKED");
                });
        verifyNoInteractions(assessments, attempts);
    }

    private static AssessmentEntity assessment(UUID id, AssessmentMode mode, AssessmentStatus status) {
        AssessmentEntity entity = new AssessmentEntity();
        entity.setId(id);
        entity.setCourseId(UUID.randomUUID());
        entity.setTitle("Sample Assessment");
        entity.setMode(mode);
        entity.setStatus(status);
        entity.setTotalPoints(BigDecimal.TEN);
        return entity;
    }
}