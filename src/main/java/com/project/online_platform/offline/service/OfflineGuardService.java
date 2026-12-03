package com.project.online_platform.offline.service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.assessment.dto.AssessmentResponse;
import com.project.online_platform.assessment.model.AssessmentAttemptEntity;
import com.project.online_platform.assessment.model.AssessmentEntity;
import com.project.online_platform.assessment.model.AssessmentMode;
import com.project.online_platform.assessment.model.AssessmentStatus;
import com.project.online_platform.assessment.model.AttemptStatus;
import com.project.online_platform.assessment.repository.AssessmentAttemptRepository;
import com.project.online_platform.assessment.repository.AssessmentQuestionRepository;
import com.project.online_platform.assessment.repository.AssessmentRepository;
import com.project.online_platform.offline.dto.OfflineSyncRequest;
import com.project.online_platform.offline.dto.OfflineSyncResponse;
import com.project.online_platform.pkg.exception.ApiException;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.UserRepository;

@Service
public class OfflineGuardService {

    private final UserRepository users;
    private final AssessmentRepository assessments;
    private final AssessmentQuestionRepository questions;
    private final AssessmentAttemptRepository attempts;

    public OfflineGuardService(UserRepository users,
                               AssessmentRepository assessments,
                               AssessmentQuestionRepository questions,
                               AssessmentAttemptRepository attempts) {
        this.users = users;
        this.assessments = assessments;
        this.questions = questions;
        this.attempts = attempts;
    }

    @Transactional(readOnly = true)
    public AssessmentResponse getPracticePackage(UUID userId, UUID assessmentId) {
        verifyActiveUser(userId);

        AssessmentEntity assessment = assessments.findById(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));

        if (assessment.getStatus() != AssessmentStatus.PUBLISHED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ASSESSMENT_NOT_PUBLISHED", "Assessment is not published");
        }
        if (assessment.getMode() != AssessmentMode.PRACTICE) {
            throw new ApiException(HttpStatus.FORBIDDEN, "OFFLINE_GRADED_DOWNLOAD_FORBIDDEN",
                    "Only PRACTICE assessments can be downloaded for offline use");
        }

        List<AssessmentResponse.QuestionDto> questionDtos = questions
                .findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)
                .stream()
                .map(AssessmentResponse.QuestionDto::withAnswer)
                .toList();

        return AssessmentResponse.from(assessment, questionDtos);
    }

    @Transactional
    public OfflineSyncResponse syncOfflineAttempts(UUID userId, OfflineSyncRequest request) {
        verifyActiveUser(userId);

        List<UUID> syncedIds = new ArrayList<>();
        for (OfflineSyncRequest.SyncItem item : request.items()) {
            AssessmentEntity assessment = assessments.findById(item.assessmentId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND",
                            "Assessment not found: " + item.assessmentId()));

            if (assessment.getMode() == AssessmentMode.GRADED) {
                throw new ApiException(HttpStatus.FORBIDDEN, "OFFLINE_GRADED_SUBMISSION_FORBIDDEN",
                        "GRADED assessments cannot be submitted from offline queue: " + item.assessmentId());
            }

            AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
            attempt.setAssessmentId(assessment.getId());
            attempt.setStudentId(userId);
            attempt.setStatus(AttemptStatus.GRADED);
            attempt.setOfflineSync(true);
            attempt.setScore(item.score());
            attempt.setSubmittedAt(item.completedAt());

            AssessmentAttemptEntity saved = attempts.save(attempt);
            syncedIds.add(saved.getId());
        }

        return new OfflineSyncResponse(syncedIds.size(), syncedIds);
    }

    private void verifyActiveUser(UUID userId) {
        UserEntity user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found"));
        if (user.getStatus() == AccountStatus.LOCKED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED", "Locked accounts cannot sync offline data");
        }
    }
}