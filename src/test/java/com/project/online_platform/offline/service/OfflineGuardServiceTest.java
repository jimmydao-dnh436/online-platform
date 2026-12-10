package com.project.online_platform.offline.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.project.online_platform.assessment.AssessmentApi;
import com.project.online_platform.assessment.OfflinePracticeOutcome;
import com.project.online_platform.assessment.PracticePackageView;
import com.project.online_platform.offline.dto.OfflineSyncRequest;
import com.project.online_platform.offline.dto.OfflineSyncResponse;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.user.UserApi;

@ExtendWith(MockitoExtension.class)
class OfflineGuardServiceTest {

    @Mock
    private UserApi userApi;
    @Mock
    private AssessmentApi assessmentApi;

    @InjectMocks
    private OfflineGuardService service;

    private UUID userId;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
    }

    @Test
    void getPracticePackageDelegatesToAssessmentApiWhenUserIsActive() {
        UUID assessmentId = UUID.randomUUID();
        PracticePackageView expected = new PracticePackageView(
                assessmentId,
                UUID.randomUUID(),
                null,
                "Sample Practice",
                null,
                "PRACTICE",
                "PUBLISHED",
                15,
                null,
                BigDecimal.TEN,
                true,
                0L,
                Instant.parse("2026-12-03T09:00:00Z"),
                Instant.parse("2026-12-03T09:00:00Z"),
                List.of(new PracticePackageView.QuestionView(
                        UUID.randomUUID(), 1, "MULTIPLE_CHOICE", "2 + 2 = ?",
                        "[\"3\",\"4\"]", "4", "Basic math", BigDecimal.TEN)));

        when(userApi.isActive(userId)).thenReturn(true);
        when(assessmentApi.getPracticePackage(userId, assessmentId)).thenReturn(expected);

        PracticePackageView result = service.getPracticePackage(userId, assessmentId);

        assertThat(result).isEqualTo(expected);
        assertThat(result.questions().get(0).correctAnswer()).isEqualTo("4");
    }

    @Test
    void getPracticePackageRejectsInactiveOrLockedAccount() {
        UUID assessmentId = UUID.randomUUID();
        when(userApi.isActive(userId)).thenReturn(false);

        assertThatThrownBy(() -> service.getPracticePackage(userId, assessmentId))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo("ACCOUNT_LOCKED");
                });
        verifyNoInteractions(assessmentApi);
    }

    @Test
    void syncOfflineAttemptsReportsAppliedDuplicateAndRejectedPerItem() {
        UUID practiceId1 = UUID.randomUUID();
        UUID practiceId2 = UUID.randomUUID();
        UUID gradedId = UUID.randomUUID();
        UUID local1 = UUID.randomUUID();
        UUID local2 = UUID.randomUUID();
        UUID local3 = UUID.randomUUID();
        UUID attemptId1 = UUID.randomUUID();
        UUID existingAttemptId2 = UUID.randomUUID();
        Instant start = Instant.parse("2026-12-03T10:00:00Z");
        Instant end = Instant.parse("2026-12-03T10:05:00Z");

        when(userApi.isActive(userId)).thenReturn(true);
        when(assessmentApi.recordOfflinePractice(userId, practiceId1, local1, BigDecimal.valueOf(8.5), start, end))
                .thenReturn(OfflinePracticeOutcome.applied(attemptId1));
        when(assessmentApi.recordOfflinePractice(userId, practiceId2, local2, BigDecimal.TEN, start, end))
                .thenReturn(OfflinePracticeOutcome.duplicate(existingAttemptId2));
        when(assessmentApi.recordOfflinePractice(userId, gradedId, local3, BigDecimal.TEN, start, end))
                .thenReturn(OfflinePracticeOutcome.rejected("OFFLINE_GRADED_SUBMISSION_FORBIDDEN",
                        "GRADED assessments cannot be submitted from offline queue"));

        OfflineSyncRequest request = new OfflineSyncRequest(List.of(
                new OfflineSyncRequest.SyncItem(local1, practiceId1, BigDecimal.valueOf(8.5), start, end),
                new OfflineSyncRequest.SyncItem(local2, practiceId2, BigDecimal.TEN, start, end),
                new OfflineSyncRequest.SyncItem(local3, gradedId, BigDecimal.TEN, start, end)));

        OfflineSyncResponse response = service.syncOfflineAttempts(userId, request);

        assertThat(response.syncedCount()).isEqualTo(1);
        assertThat(response.syncedAttemptIds()).containsExactly(attemptId1);
        assertThat(response.results()).hasSize(3);
        assertThat(response.results().get(0).status()).isEqualTo(OfflineSyncResponse.ItemStatus.APPLIED);
        assertThat(response.results().get(1).status()).isEqualTo(OfflineSyncResponse.ItemStatus.DUPLICATE);
        assertThat(response.results().get(1).attemptId()).isEqualTo(existingAttemptId2);
        assertThat(response.results().get(2).status()).isEqualTo(OfflineSyncResponse.ItemStatus.REJECTED);
        assertThat(response.results().get(2).code()).isEqualTo("OFFLINE_GRADED_SUBMISSION_FORBIDDEN");
    }

    @Test
    void syncOfflineAttemptsRejectsLockedAccount() {
        when(userApi.isActive(userId)).thenReturn(false);

        OfflineSyncRequest request = new OfflineSyncRequest(List.of(
                new OfflineSyncRequest.SyncItem(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.TEN,
                        Instant.now(), Instant.now())));

        assertThatThrownBy(() -> service.syncOfflineAttempts(userId, request))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo("ACCOUNT_LOCKED");
                });
        verifyNoInteractions(assessmentApi);
    }
}