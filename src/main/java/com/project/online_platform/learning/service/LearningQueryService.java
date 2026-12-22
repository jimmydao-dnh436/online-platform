package com.project.online_platform.learning.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.learning.CourseEnrolmentStats;
import com.project.online_platform.learning.EnrolmentProgress;
import com.project.online_platform.learning.EnrolmentStatus;
import com.project.online_platform.learning.EnrolmentSummary;
import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.learning.PlatformEnrolmentStats;
import com.project.online_platform.learning.entity.EnrolmentEntity;
import com.project.online_platform.learning.repository.EnrolmentRepository;

/** Implementation of {@link LearningApi} for other modules. */
@Service
@Transactional(readOnly = true)
public class LearningQueryService implements LearningApi {

    private final EnrolmentRepository enrolments;
    private final EnrolmentProgressCalculator progressCalculator;

    public LearningQueryService(EnrolmentRepository enrolments, EnrolmentProgressCalculator progressCalculator) {
        this.enrolments = enrolments;
        this.progressCalculator = progressCalculator;
    }

    @Override
    public boolean isEnrolled(UUID userId, UUID courseId) {
        return enrolments.findByUserIdAndCourseId(userId, courseId).map(EnrolmentEntity::grantsAccess).orElse(false);
    }

    @Override
    public List<UUID> findEnrolledUserIds(UUID courseId) {
        return enrolments.findEnrolledUserIds(courseId);
    }

    @Override
    public Page<EnrolmentSummary> findCourseEnrolments(UUID courseId, EnrolmentStatus status, Pageable pageable) {
        Page<EnrolmentEntity> page = status == null ? enrolments.findByCourse(courseId, pageable)
                : enrolments.findByCourseAndStatus(courseId, status, pageable);
        Map<UUID, EnrolmentProgress> progress = progressCalculator.of(page.getContent());
        return page.map(e -> toSummary(e, progress.get(e.getId())));
    }

    @Override
    public PlatformEnrolmentStats platformStats(Instant now) {
        Instant since = now.minus(Duration.ofDays(30));
        return new PlatformEnrolmentStats(enrolments.count(),
                enrolments.countEnrolledBetween(since, now),
                enrolments.countCompletedBetween(since, now),
                enrolments.countActiveLearnersSince(now.minus(Duration.ofDays(7))));
    }

    @Override
    public List<CourseEnrolmentStats> allCourseStats() {
        List<Object[]> rows = enrolments.countByStatusForAllCourses();
        Set<UUID> courseIds = new LinkedHashSet<>();
        rows.forEach(row -> courseIds.add((UUID) row[0]));
        Map<UUID, Integer> averageProgress = new HashMap<>();
        for (UUID courseId : courseIds) {
            List<EnrolmentEntity> open = enrolments.findByCourseIdAndStatusNot(courseId, EnrolmentStatus.DROPPED);
            double mean = progressCalculator.of(open).values().stream().mapToInt(EnrolmentProgress::percent).average()
                    .orElse(0);
            averageProgress.put(courseId, (int) Math.round(mean));
        }
        return aggregate(rows, averageProgress);
    }

    /** Rows [courseId, status, count] and the average progress per course -> one record per course. */
    static List<CourseEnrolmentStats> aggregate(List<Object[]> rows, Map<UUID, Integer> averageProgress) {
        Map<UUID, long[]> counts = new LinkedHashMap<>(); // active, completed, dropped
        for (Object[] row : rows) {
            long[] c = counts.computeIfAbsent((UUID) row[0], k -> new long[3]);
            long n = ((Number) row[2]).longValue();
            switch ((EnrolmentStatus) row[1]) {
                case ACTIVE -> c[0] += n;
                case COMPLETED -> c[1] += n;
                case DROPPED -> c[2] += n;
            }
        }
        List<CourseEnrolmentStats> result = new ArrayList<>();
        counts.forEach((courseId, c) -> result.add(new CourseEnrolmentStats(courseId, c[0] + c[1] + c[2], c[0], c[1],
                c[2], averageProgress.getOrDefault(courseId, 0))));
        return result;
    }

    private static EnrolmentSummary toSummary(EnrolmentEntity e, EnrolmentProgress p) {
        return new EnrolmentSummary(e.getId(), e.getUserId(), e.getCourseId(), e.getStatus(), p.percent(),
                p.completedLessons(), p.totalLessons(), e.getEnrolledAt(), e.getLastAccessedAt(), e.getCompletedAt());
    }
}
