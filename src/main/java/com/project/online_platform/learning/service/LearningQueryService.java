package com.project.online_platform.learning.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.learning.CourseEnrolmentStats;
import com.project.online_platform.learning.EnrolmentStatus;
import com.project.online_platform.learning.EnrolmentSummary;
import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.learning.LessonProgressSummary;
import com.project.online_platform.learning.PlatformEnrolmentStats;
import com.project.online_platform.learning.entity.EnrolmentEntity;
import com.project.online_platform.learning.repository.EnrolmentRepository;
import com.project.online_platform.learning.repository.LessonProgressRepository;

/** Implementation of {@link LearningApi} for other modules. */
@Service
@Transactional(readOnly = true)
public class LearningQueryService implements LearningApi {

    private final EnrolmentRepository enrolments;
    private final LessonProgressRepository progress;

    public LearningQueryService(EnrolmentRepository enrolments, LessonProgressRepository progress) {
        this.enrolments = enrolments;
        this.progress = progress;
    }

    @Override
    public boolean isEnrolled(UUID userId, UUID courseId) {
        return enrolments.findByUserIdAndCourseId(userId, courseId).map(EnrolmentEntity::grantsAccess).orElse(false);
    }

    @Override
    public Optional<EnrolmentSummary> findEnrolment(UUID userId, UUID courseId) {
        return enrolments.findByUserIdAndCourseId(userId, courseId).map(LearningQueryService::toSummary);
    }

    @Override
    public List<EnrolmentSummary> findUserEnrolments(UUID userId) {
        return enrolments.findByUserIdOrderByEnrolledAtDesc(userId).stream().map(LearningQueryService::toSummary)
                .toList();
    }

    @Override
    public Page<EnrolmentSummary> findCourseEnrolments(UUID courseId, EnrolmentStatus status, Pageable pageable) {
        Page<EnrolmentEntity> page = status == null ? enrolments.findByCourse(courseId, pageable)
                : enrolments.findByCourseAndStatus(courseId, status, pageable);
        return page.map(LearningQueryService::toSummary);
    }

    @Override
    public List<LessonProgressSummary> findLessonProgress(UUID enrolmentId) {
        return progress.findByEnrolmentId(enrolmentId).stream()
                .map(p -> new LessonProgressSummary(p.getLessonId(), p.getStatus().name(), p.getFurthestSeconds(),
                        p.getCompletedAt(), p.getUpdatedAt()))
                .toList();
    }

    @Override
    public CourseEnrolmentStats courseStats(UUID courseId) {
        List<CourseEnrolmentStats> stats = aggregate(enrolments.countByStatusForCourse(courseId));
        return stats.isEmpty() ? new CourseEnrolmentStats(courseId, 0, 0, 0, 0, 0) : stats.get(0);
    }

    @Override
    public List<CourseEnrolmentStats> allCourseStats() {
        return aggregate(enrolments.countByStatusForAllCourses());
    }

    @Override
    public Map<UUID, Long> lessonCompletionCounts(UUID courseId) {
        Map<UUID, Long> counts = new HashMap<>();
        for (Object[] row : progress.countCompletionsByLesson(courseId)) {
            counts.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }

    @Override
    public PlatformEnrolmentStats platformStats(Instant from, Instant to) {
        return new PlatformEnrolmentStats(enrolments.count(),
                enrolments.findEnrolledAtBetween(from, to).size(),
                enrolments.findCompletedAtBetween(from, to).size(),
                enrolments.countActiveLearnersSince(to.minus(Duration.ofDays(7))));
    }

    @Override
    public List<Instant> enrolmentTimes(Instant from, Instant to) {
        return enrolments.findEnrolledAtBetween(from, to);
    }

    @Override
    public List<Instant> completionTimes(Instant from, Instant to) {
        return enrolments.findCompletedAtBetween(from, to);
    }

    /** Rows [courseId, status, count, avg progress] -> one record per course (average over ACTIVE + COMPLETED). */
    static List<CourseEnrolmentStats> aggregate(List<Object[]> rows) {
        Map<UUID, long[]> counts = new LinkedHashMap<>(); // active, completed, dropped
        Map<UUID, double[]> progressSum = new HashMap<>(); // weighted sum, n
        for (Object[] row : rows) {
            UUID courseId = (UUID) row[0];
            EnrolmentStatus status = (EnrolmentStatus) row[1];
            long n = ((Number) row[2]).longValue();
            double avg = row[3] == null ? 0 : ((Number) row[3]).doubleValue();
            long[] c = counts.computeIfAbsent(courseId, k -> new long[3]);
            switch (status) {
                case ACTIVE -> c[0] += n;
                case COMPLETED -> c[1] += n;
                case DROPPED -> c[2] += n;
            }
            if (status != EnrolmentStatus.DROPPED) {
                double[] s = progressSum.computeIfAbsent(courseId, k -> new double[2]);
                s[0] += avg * n;
                s[1] += n;
            }
        }
        List<CourseEnrolmentStats> result = new ArrayList<>();
        counts.forEach((courseId, c) -> {
            double[] s = progressSum.getOrDefault(courseId, new double[2]);
            int avgProgress = s[1] == 0 ? 0 : (int) Math.round(s[0] / s[1]);
            result.add(new CourseEnrolmentStats(courseId, c[0] + c[1] + c[2], c[0], c[1], c[2], avgProgress));
        });
        return result;
    }

    private static EnrolmentSummary toSummary(EnrolmentEntity e) {
        return new EnrolmentSummary(e.getId(), e.getUserId(), e.getCourseId(), e.getStatus(), e.getProgressPercent(),
                e.getCompletedLessons(), e.getTotalLessons(), e.getEnrolledAt(), e.getCompletedAt(),
                e.getLastAccessedAt());
    }
}
