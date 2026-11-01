package com.project.online_platform.learning.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.learning.EnrolmentProgress;
import com.project.online_platform.learning.EnrolmentStatus;
import com.project.online_platform.learning.entity.EnrolmentEntity;

public record EnrolmentResponse(
        UUID id,
        UUID courseId,
        EnrolmentStatus status,
        int progressPercent,
        int completedLessons,
        int totalLessons,
        Instant enrolledAt,
        Instant completedAt,
        UUID lastLessonId,
        Instant lastAccessedAt) {

    public static EnrolmentResponse from(EnrolmentEntity e, EnrolmentProgress progress) {
        return new EnrolmentResponse(e.getId(), e.getCourseId(), e.getStatus(), progress.percent(),
                progress.completedLessons(), progress.totalLessons(), e.getEnrolledAt(), e.getCompletedAt(),
                e.getLastLessonId(), e.getLastAccessedAt());
    }
}
