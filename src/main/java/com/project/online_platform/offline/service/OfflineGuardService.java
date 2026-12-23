package com.project.online_platform.offline.service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.project.online_platform.assessment.AssessmentApi;
import com.project.online_platform.assessment.OfflinePracticeOutcome;
import com.project.online_platform.assessment.PracticePackageView;
import com.project.online_platform.offline.dto.OfflineSyncRequest;
import com.project.online_platform.offline.dto.OfflineSyncResponse;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.user.UserApi;

@Service
public class OfflineGuardService {

    private final UserApi userApi;
    private final AssessmentApi assessmentApi;

    public OfflineGuardService(UserApi userApi, AssessmentApi assessmentApi) {
        this.userApi = userApi;
        this.assessmentApi = assessmentApi;
    }

    /**
     * Passes the request to the Assessment module through its public {@code AssessmentApi}, which decides who may
     * download: an enrolled learner, a PUBLISHED PRACTICE assessment. The returned package includes the correct answers
     * on purpose, so the device can grade a practice attempt offline; this class must not strip them and does not
     * decide enrolment itself (see OfflineSyncController and PracticePackagePostgresTest).
     */
    public PracticePackageView getPracticePackage(UUID userId, UUID assessmentId) {
        verifyActiveUser(userId);
        return assessmentApi.getPracticePackage(userId, assessmentId);
    }

    public OfflineSyncResponse syncOfflineAttempts(UUID userId, OfflineSyncRequest request) {
        verifyActiveUser(userId);

        List<UUID> syncedIds = new ArrayList<>();
        List<OfflineSyncResponse.ItemResult> results = new ArrayList<>();

        for (OfflineSyncRequest.SyncItem item : request.items()) {
            OfflinePracticeOutcome outcome = record(userId, item);

            if (outcome.rejectionCode() != null) {
                results.add(new OfflineSyncResponse.ItemResult(
                        item.localAttemptId(),
                        item.assessmentId(),
                        OfflineSyncResponse.ItemStatus.REJECTED,
                        null,
                        outcome.rejectionCode(),
                        outcome.rejectionReason()));
            } else if (outcome.duplicate()) {
                results.add(new OfflineSyncResponse.ItemResult(
                        item.localAttemptId(),
                        item.assessmentId(),
                        OfflineSyncResponse.ItemStatus.DUPLICATE,
                        outcome.attemptId(),
                        null,
                        null));
            } else {
                syncedIds.add(outcome.attemptId());
                results.add(new OfflineSyncResponse.ItemResult(
                        item.localAttemptId(),
                        item.assessmentId(),
                        OfflineSyncResponse.ItemStatus.APPLIED,
                        outcome.attemptId(),
                        null,
                        null));
            }
        }

        return new OfflineSyncResponse(syncedIds.size(), syncedIds, results);
    }

    /**
     * Each call is its own transaction. When the same item arrives twice at once, both find no record and the unique key
     * refuses the second insert: asking again then finds the stored record and answers DUPLICATE, so one racing item
     * does not fail the whole batch. A violation with another cause fails again and is reported as before.
     */
    private OfflinePracticeOutcome record(UUID userId, OfflineSyncRequest.SyncItem item) {
        try {
            return recordOnce(userId, item);
        } catch (DataIntegrityViolationException e) {
            return recordOnce(userId, item);
        }
    }

    private OfflinePracticeOutcome recordOnce(UUID userId, OfflineSyncRequest.SyncItem item) {
        return assessmentApi.recordOfflinePractice(
                userId,
                item.assessmentId(),
                item.localAttemptId(),
                item.score(),
                item.startedAt(),
                item.completedAt());
    }

    private void verifyActiveUser(UUID userId) {
        if (!userApi.isActive(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED",
                    "Inactive or locked accounts cannot sync offline data");
        }
    }
}