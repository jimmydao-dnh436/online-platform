package com.project.online_platform.admin.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.project.online_platform.learning.EnrolmentStatus;

/**
 * FR-ADM-08 individual learner report. {@code assessments} stays empty until the Assessment module offers a
 * public API; {@code username} and {@code displayName} are null until the account module implements
 * {@code AccountAdministration}.
 */
public record LearnerReportResponse(UUID userId, String username, String displayName, List<CourseProgress> courses) {

    public record CourseProgress(UUID courseId, String title, EnrolmentStatus status, int progressPercent,
            Instant enrolledAt, Instant lastAccessedAt, Instant completedAt, List<LessonItem> lessons,
            List<AssessmentItem> assessments) {
    }

    public record LessonItem(UUID lessonId, String status, Instant completedAt) {
    }

    public record AssessmentItem(UUID assessmentId, String title, Double score, Double maxScore) {
    }
}
