package com.project.online_platform.assessment.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.assessment.AssessmentApi;
import com.project.online_platform.assessment.OfflinePracticeOutcome;
import com.project.online_platform.assessment.PracticePackageView;
import com.project.online_platform.assessment.model.AssessmentAttemptEntity;
import com.project.online_platform.assessment.model.AssessmentEntity;
import com.project.online_platform.assessment.model.AssessmentMode;
import com.project.online_platform.assessment.model.AssessmentQuestionEntity;
import com.project.online_platform.assessment.model.AssessmentStatus;
import com.project.online_platform.assessment.model.AttemptStatus;
import com.project.online_platform.assessment.repository.AssessmentAttemptRepository;
import com.project.online_platform.assessment.repository.AssessmentQuestionRepository;
import com.project.online_platform.assessment.repository.AssessmentRepository;
import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.shared.error.ApiException;

@Service
public class AssessmentApiAdapter implements AssessmentApi {

    /** Clock drift between a device and the server that is still accepted for client-reported timestamps. */
    private static final Duration MAX_CLIENT_CLOCK_AHEAD = Duration.ofMinutes(5);

    private final AssessmentRepository assessments;
    private final AssessmentQuestionRepository questions;
    private final AssessmentAttemptRepository attempts;
    private final LearningApi learningApi;
    private final Clock clock;

    public AssessmentApiAdapter(AssessmentRepository assessments,
                                AssessmentQuestionRepository questions,
                                AssessmentAttemptRepository attempts,
                                LearningApi learningApi,
                                Clock clock) {
        this.assessments = assessments;
        this.questions = questions;
        this.attempts = attempts;
        this.learningApi = learningApi;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public PracticePackageView getPracticePackage(UUID studentId, UUID assessmentId) {
        AssessmentEntity assessment = assessments.findById(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));

        if (!learningApi.isEnrolled(studentId, assessment.getCourseId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_ENROLLED",
                    "You must be enrolled in this course to download practice packages");
        }
        if (assessment.getStatus() != AssessmentStatus.PUBLISHED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ASSESSMENT_NOT_PUBLISHED", "Assessment is not published");
        }
        if (assessment.getMode() != AssessmentMode.PRACTICE) {
            throw new ApiException(HttpStatus.FORBIDDEN, "OFFLINE_GRADED_DOWNLOAD_FORBIDDEN",
                    "Only PRACTICE assessments can be downloaded for offline use");
        }

        List<PracticePackageView.QuestionView> questionViews = questions
                .findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)
                .stream()
                .map(AssessmentApiAdapter::toQuestionView)
                .toList();

        return new PracticePackageView(
                assessment.getId(),
                assessment.getCourseId(),
                assessment.getLessonId(),
                assessment.getTitle(),
                assessment.getDescription(),
                assessment.getMode().name(),
                assessment.getStatus().name(),
                assessment.getTimeLimitMinutes(),
                assessment.getMaxAttempts(),
                assessment.getTotalPoints(),
                assessment.isGradesPublished(),
                assessment.getVersion(),
                assessment.getCreatedAt(),
                assessment.getUpdatedAt(),
                questionViews);
    }

    @Override
    @Transactional
    public OfflinePracticeOutcome recordOfflinePractice(UUID studentId,
                                                        UUID assessmentId,
                                                        UUID localAttemptId,
                                                        BigDecimal score,
                                                        Instant startedAt,
                                                        Instant completedAt) {
        // Without the client-generated id there is nothing to de-duplicate on: every resend of the same queued item
        // (a normal reaction to a lost response) would store one more attempt.
        if (localAttemptId == null) {
            return OfflinePracticeOutcome.rejected("LOCAL_ATTEMPT_ID_REQUIRED",
                    "localAttemptId is required so that a retried item is not recorded twice");
        }
        Optional<AssessmentAttemptEntity> existing = attempts.findByStudentIdAndLocalAttemptId(studentId, localAttemptId);
        if (existing.isPresent()) {
            return OfflinePracticeOutcome.duplicate(existing.get().getId());
        }

        AssessmentEntity assessment = assessments.findById(assessmentId).orElse(null);
        if (assessment == null) {
            return OfflinePracticeOutcome.rejected("ASSESSMENT_NOT_FOUND",
                    "Assessment not found: " + assessmentId);
        }
        if (assessment.getMode() == AssessmentMode.GRADED) {
            return OfflinePracticeOutcome.rejected("OFFLINE_GRADED_SUBMISSION_FORBIDDEN",
                    "GRADED assessments cannot be submitted from offline queue: " + assessmentId);
        }
        if (!learningApi.isEnrolled(studentId, assessment.getCourseId())) {
            return OfflinePracticeOutcome.rejected("NOT_ENROLLED",
                    "Student is not enrolled in course for assessment: " + assessmentId);
        }
        if (assessment.getStatus() != AssessmentStatus.PUBLISHED) {
            return OfflinePracticeOutcome.rejected("ASSESSMENT_NOT_PUBLISHED",
                    "Assessment is not published: " + assessmentId);
        }
        if (completedAt.isBefore(startedAt)) {
            return OfflinePracticeOutcome.rejected("INVALID_TIMESTAMPS",
                    "completedAt must not be earlier than startedAt");
        }
        Instant latestAllowed = Instant.now(clock).plus(MAX_CLIENT_CLOCK_AHEAD);
        if (startedAt.isAfter(latestAllowed) || completedAt.isAfter(latestAllowed)) {
            return OfflinePracticeOutcome.rejected("TIMESTAMP_IN_FUTURE",
                    "startedAt and completedAt must not be in the future");
        }
        if (score != null && (score.compareTo(BigDecimal.ZERO) < 0
                || score.compareTo(assessment.getTotalPoints()) > 0)) {
            return OfflinePracticeOutcome.rejected("INVALID_SCORE",
                    "Score must be between 0 and " + assessment.getTotalPoints());
        }

        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setAssessmentId(assessment.getId());
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.GRADED);
        attempt.setOfflineSync(true);
        attempt.setLocalAttemptId(localAttemptId);
        // D9: server records practice history without trusting client self-reported score as official grade
        attempt.setScore(null);
        attempt.setSubmittedAt(completedAt);

        AssessmentAttemptEntity saved = attempts.save(attempt);
        return OfflinePracticeOutcome.applied(saved.getId());
    }

    private static PracticePackageView.QuestionView toQuestionView(AssessmentQuestionEntity q) {
        return new PracticePackageView.QuestionView(
                q.getId(),
                q.getQuestionOrder(),
                q.getQuestionType().name(),
                q.getContent(),
                q.getOptionsJson(),
                q.getCorrectAnswer(),
                q.getExplanation(),
                q.getPoints());
    }
}