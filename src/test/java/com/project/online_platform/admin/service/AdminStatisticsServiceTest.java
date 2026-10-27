package com.project.online_platform.admin.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.project.online_platform.admin.dto.DashboardResponse.TrendPoint;
import com.project.online_platform.admin.dto.Granularity;
import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.learning.CourseEnrolmentStats;
import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.learning.PlatformEnrolmentStats;
import com.project.online_platform.shared.error.ApiException;

/** UC-ADM-04 (Could): BR-ADM-02, BR-ADM-03 and the trend buckets. */
class AdminStatisticsServiceTest {

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID hidden = UUID.randomUUID();
    private final LearningApi learningApi = mock(LearningApi.class);
    private final CourseApi courseApi = mock(CourseApi.class);
    private final AdminStatisticsService service =
            new AdminStatisticsService(learningApi, courseApi, AdminTestSupport.provider(null), AdminTestSupport.CLOCK);

    @Test
    void averageCompletionRateCountsPublishedCoursesOnly() {
        when(learningApi.platformStats(any(), any())).thenReturn(new PlatformEnrolmentStats(34, 5, 2, 4));
        when(learningApi.allCourseStats()).thenReturn(List.of(
                new CourseEnrolmentStats(a, 10, 5, 4, 1, 70),   // 0.4
                new CourseEnrolmentStats(b, 20, 15, 5, 0, 40),  // 0.25
                new CourseEnrolmentStats(hidden, 4, 0, 4, 0, 100)));
        when(courseApi.findCourses(any())).thenReturn(Map.of(
                a, new CourseRef(a, "A", "PUBLISHED", null, null, null),
                b, new CourseRef(b, "B", "PUBLISHED", null, null, null),
                hidden, new CourseRef(hidden, "H", "HIDDEN", null, null, null)));
        when(learningApi.enrolmentTimes(any(), any())).thenReturn(List.of());
        when(learningApi.completionTimes(any(), any())).thenReturn(List.of());

        var d = service.dashboard(null, null, Granularity.WEEK);

        assertEquals(0.325, d.figures().averageCompletionRate(), 1e-9);
        assertEquals(b, d.topCourses().get(0).courseId());
        assertEquals(LocalDate.parse("2026-09-19"), d.range().from());
    }

    @Test
    void rangeIsLimited() {
        assertEquals("VALIDATION_ERROR", assertThrows(ApiException.class,
                () -> service.dashboard(LocalDate.parse("2026-10-18"), LocalDate.parse("2026-10-01"), null)).getCode());
        assertEquals("VALIDATION_ERROR", assertThrows(ApiException.class,
                () -> service.dashboard(LocalDate.parse("2025-01-01"), LocalDate.parse("2026-10-18"), null)).getCode());
    }

    @Test
    void weeklyBucketsStartOnMonday() {
        List<TrendPoint> points = TrendBuckets.build(LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-12"),
                Granularity.WEEK, List.of(Instant.parse("2026-10-06T08:00:00Z")), List.of());
        assertEquals(List.of(LocalDate.parse("2026-09-28"), LocalDate.parse("2026-10-05"), LocalDate.parse("2026-10-12")),
                points.stream().map(TrendPoint::periodStart).toList());
        assertEquals(1, points.get(1).newEnrolments());
    }
}
