package com.project.online_platform.admin.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.admin.dto.DashboardResponse;
import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.learning.CourseEnrolmentStats;
import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.learning.PlatformEnrolmentStats;

/**
 * UC-ADM-04 View dashboard (FR-ADM-07, Could). Reads only through the public APIs of the Learning and Course modules.
 */
@Service
@Transactional(readOnly = true)
public class AdminStatisticsService {

    private final LearningApi learningApi;
    private final CourseApi courseApi;
    private final Clock clock;

    public AdminStatisticsService(LearningApi learningApi, CourseApi courseApi, Clock clock) {
        this.learningApi = learningApi;
        this.courseApi = courseApi;
        this.clock = clock;
    }

    /** Figures of the platform and of every course with at least one enrolment, at the moment of the request. */
    public DashboardResponse dashboard() {
        Instant now = clock.instant();
        PlatformEnrolmentStats platform = learningApi.platformStats(now);
        List<CourseEnrolmentStats> perCourse = learningApi.allCourseStats();
        Map<UUID, CourseRef> courses = perCourse.isEmpty() ? Map.of()
                : courseApi.findCourses(perCourse.stream().map(CourseEnrolmentStats::courseId).toList());

        // A course the Course module no longer returns is left out.
        List<DashboardResponse.CourseFigures> rows = perCourse.stream()
                .filter(s -> courses.containsKey(s.courseId()))
                .sorted(Comparator.comparingLong(CourseEnrolmentStats::total).reversed()
                        .thenComparing(s -> s.courseId().toString()))
                .map(s -> {
                    CourseRef c = courses.get(s.courseId());
                    return new DashboardResponse.CourseFigures(s.courseId(), c.title(), c.visibility(), s.total(),
                            s.active(), s.completed(), s.dropped(), round4(s.completionRate()),
                            s.averageProgressPercent());
                })
                .toList();

        double average = rows.stream()
                .filter(r -> CourseRef.PUBLISHED.equals(r.status())) // BR-ADM-02
                .mapToDouble(DashboardResponse.CourseFigures::completionRate)
                .average().orElse(0.0);
        return new DashboardResponse(now,
                new DashboardResponse.Figures(platform.totalEnrolments(), platform.newEnrolmentsLast30Days(),
                        platform.completionsLast30Days(), platform.activeLearnersLast7Days(), round4(average)),
                rows);
    }

    private static double round4(double v) {
        return Math.round(v * 10_000) / 10_000.0;
    }
}
