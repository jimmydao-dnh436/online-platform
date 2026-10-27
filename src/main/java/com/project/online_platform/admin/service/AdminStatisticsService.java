package com.project.online_platform.admin.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.admin.dto.CourseStatisticsResponse;
import com.project.online_platform.admin.dto.DashboardResponse;
import com.project.online_platform.admin.dto.Granularity;
import com.project.online_platform.admin.dto.LearnerReportResponse;
import com.project.online_platform.admin.exception.AdminErrors;
import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.course.LessonRef;
import com.project.online_platform.learning.CourseEnrolmentStats;
import com.project.online_platform.learning.EnrolmentSummary;
import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.learning.PlatformEnrolmentStats;
import com.project.online_platform.shared.contract.AccountAdministration;
import com.project.online_platform.shared.contract.UserAccountView;

/**
 * UC-ADM-04 View dashboard and learner reports (FR-ADM-07, FR-ADM-08, FR-ADM-11). All Could.
 * Reads only through public APIs of other modules.
 */
@Service
@Transactional(readOnly = true)
public class AdminStatisticsService {

    public static final int MAX_RANGE_DAYS = 366;
    public static final int CSV_MAX_ROWS = 10_000;
    private static final int TOP_COURSES = 5;

    private final LearningApi learningApi;
    private final CourseApi courseApi;
    private final ObjectProvider<AccountAdministration> accounts;
    private final Clock clock;

    public AdminStatisticsService(LearningApi learningApi, CourseApi courseApi,
            ObjectProvider<AccountAdministration> accounts, Clock clock) {
        this.learningApi = learningApi;
        this.courseApi = courseApi;
        this.accounts = accounts;
        this.clock = clock;
    }

    /** FR-ADM-07. Default range: the last 30 days (UTC). */
    public DashboardResponse dashboard(LocalDate from, LocalDate to, Granularity granularity) {
        LocalDate end = to == null ? LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC) : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        Granularity g = granularity == null ? Granularity.DAY : granularity;
        if (start.isAfter(end)) {
            throw AdminErrors.invalidDateRange("must not be after 'to'");
        }
        if (ChronoUnit.DAYS.between(start, end) + 1 > MAX_RANGE_DAYS) {
            throw AdminErrors.invalidDateRange("the range can cover at most " + MAX_RANGE_DAYS + " days");
        }
        Instant fromTs = start.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant toTs = end.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        PlatformEnrolmentStats platform = learningApi.platformStats(fromTs, toTs);
        List<CourseEnrolmentStats> perCourse = learningApi.allCourseStats();
        Map<UUID, CourseRef> courses = perCourse.isEmpty() ? Map.of()
                : courseApi.findCourses(perCourse.stream().map(CourseEnrolmentStats::courseId).toList());

        double average = perCourse.stream()
                .filter(s -> s.total() > 0)
                .filter(s -> courses.containsKey(s.courseId()) && courses.get(s.courseId()).isPublished()) // BR-ADM-02
                .mapToDouble(CourseEnrolmentStats::completionRate)
                .average().orElse(0.0);
        List<DashboardResponse.TopCourse> top = perCourse.stream()
                .sorted(Comparator.comparingLong(CourseEnrolmentStats::total).reversed()
                        .thenComparing(s -> s.courseId().toString()))
                .limit(TOP_COURSES)
                .map(s -> new DashboardResponse.TopCourse(s.courseId(),
                        courses.containsKey(s.courseId()) ? courses.get(s.courseId()).title() : null, s.total(),
                        round4(s.completionRate())))
                .toList();
        return new DashboardResponse(new DashboardResponse.Range(start, end, g),
                new DashboardResponse.Figures(platform.totalEnrolments(), platform.newEnrolments(),
                        platform.completionsInRange(), platform.activeLearnersLast7Days(), round4(average)),
                TrendBuckets.build(start, end, g, learningApi.enrolmentTimes(fromTs, toTs),
                        learningApi.completionTimes(fromTs, toTs)),
                top);
    }

    /** Figures of one course, with completions per lesson in course order. */
    public CourseStatisticsResponse courseStatistics(UUID courseId) {
        CourseRef course = courseApi.findCourse(courseId).orElseThrow(AdminErrors::courseNotFound);
        CourseEnrolmentStats s = learningApi.courseStats(courseId);
        Map<UUID, Long> completions = learningApi.lessonCompletionCounts(courseId);
        List<LessonRef> lessons = courseApi.findOrderedLessons(courseId);
        List<CourseStatisticsResponse.LessonCompletion> perLesson = new ArrayList<>();
        for (int i = 0; i < lessons.size(); i++) {
            LessonRef l = lessons.get(i);
            perLesson.add(new CourseStatisticsResponse.LessonCompletion(l.lessonId(), l.title(), i + 1,
                    completions.getOrDefault(l.lessonId(), 0L)));
        }
        return new CourseStatisticsResponse(courseId, course.title(), course.visibility(), s.total(), s.active(),
                s.completed(), s.dropped(), round4(s.completionRate()), s.averageProgressPercent(), perLesson);
    }

    /** FR-ADM-08: lesson progress and completion of every course of one learner. */
    public LearnerReportResponse learnerReport(UUID userId) {
        List<EnrolmentSummary> enrolments = learningApi.findUserEnrolments(userId);
        Set<UUID> courseIds = enrolments.stream().map(EnrolmentSummary::courseId).collect(Collectors.toSet());
        Map<UUID, CourseRef> courses = courseIds.isEmpty() ? Map.of() : courseApi.findCourses(courseIds);
        List<LearnerReportResponse.CourseProgress> items = enrolments.stream().map(e -> {
            var lessons = learningApi.findLessonProgress(e.enrolmentId()).stream()
                    .map(p -> new LearnerReportResponse.LessonItem(p.lessonId(), p.status(), p.completedAt()))
                    .toList();
            CourseRef c = courses.get(e.courseId());
            return new LearnerReportResponse.CourseProgress(e.courseId(), c == null ? null : c.title(), e.status(),
                    e.progressPercent(), e.enrolledAt(), e.lastAccessedAt(), e.completedAt(), lessons,
                    List.<LearnerReportResponse.AssessmentItem>of());
        }).toList();
        AccountAdministration accountApi = accounts.getIfAvailable();
        UserAccountView user = accountApi == null ? null : accountApi.findUser(userId).orElse(null);
        if (accountApi != null && user == null && enrolments.isEmpty()) {
            throw AdminErrors.userNotFound();
        }
        return new LearnerReportResponse(userId, user == null ? null : user.username(),
                user == null ? null : user.displayName(), items);
    }

    /** FR-ADM-11: learners of a course as CSV, UTF-8 with BOM so Excel shows Vietnamese names correctly. */
    public byte[] courseLearnersCsv(UUID courseId) {
        courseApi.findCourse(courseId).orElseThrow(AdminErrors::courseNotFound);
        StringBuilder sb = new StringBuilder("﻿");
        sb.append("userId,status,progressPercent,completedLessons,totalLessons,enrolledAt,lastAccessedAt,completedAt\r\n");
        int written = 0;
        for (int page = 0; written < CSV_MAX_ROWS; page++) {
            Page<EnrolmentSummary> chunk = learningApi.findCourseEnrolments(courseId, null, PageRequest.of(page, 500));
            for (EnrolmentSummary e : chunk.getContent()) {
                if (written++ >= CSV_MAX_ROWS) {
                    break;
                }
                sb.append(e.userId()).append(',').append(e.status()).append(',').append(e.progressPercent())
                        .append(',').append(e.completedLessons()).append(',').append(e.totalLessons()).append(',')
                        .append(text(e.enrolledAt())).append(',').append(text(e.lastAccessedAt())).append(',')
                        .append(text(e.completedAt())).append("\r\n");
            }
            if (!chunk.hasNext()) {
                break;
            }
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String text(Instant t) {
        return t == null ? "" : t.toString();
    }

    private static double round4(double v) {
        return Math.round(v * 10_000) / 10_000.0;
    }
}
