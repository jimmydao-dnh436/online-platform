package com.project.online_platform.admin.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.learning.CourseEnrolmentStats;
import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.learning.PlatformEnrolmentStats;

/** UC-ADM-04 (Could): BR-ADM-02 and BR-ADM-03. */
class AdminStatisticsServiceTest {

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID hidden = UUID.randomUUID();
    private final LearningApi learningApi = mock(LearningApi.class);
    private final CourseApi courseApi = mock(CourseApi.class);
    private final AdminStatisticsService service =
            new AdminStatisticsService(learningApi, courseApi, AdminTestSupport.CLOCK);

    @Test
    void averageCompletionRateCountsPublishedCoursesOnly() {
        when(learningApi.platformStats(AdminTestSupport.NOW)).thenReturn(new PlatformEnrolmentStats(34, 5, 2, 4));
        when(learningApi.allCourseStats()).thenReturn(List.of(
                new CourseEnrolmentStats(a, 10, 5, 4, 1, 70),   // 0.4
                new CourseEnrolmentStats(b, 20, 15, 5, 0, 40),  // 0.25
                new CourseEnrolmentStats(hidden, 4, 0, 4, 0, 100)));
        when(courseApi.findCourses(any())).thenReturn(Map.of(
                a, new CourseRef(a, "A", "PUBLISHED", null, null, null),
                b, new CourseRef(b, "B", "PUBLISHED", null, null, null),
                hidden, new CourseRef(hidden, "H", "HIDDEN", null, null, null)));

        var d = service.dashboard();

        assertEquals(AdminTestSupport.NOW, d.generatedAt());
        assertEquals(34, d.figures().totalEnrolments());
        assertEquals(5, d.figures().newEnrolmentsLast30Days());
        assertEquals(0.325, d.figures().averageCompletionRate(), 1e-9);
        assertEquals(b, d.courses().get(0).courseId(), "most enrolments first");
        assertEquals("HIDDEN", d.courses().get(2).status());
        assertEquals(0.4, d.courses().get(1).completionRate(), 1e-9);
    }

    @Test
    void aCourseThatTheCourseModuleNoLongerReturnsIsLeftOut() {
        when(learningApi.platformStats(any())).thenReturn(new PlatformEnrolmentStats(10, 0, 0, 0));
        when(learningApi.allCourseStats()).thenReturn(List.of(
                new CourseEnrolmentStats(a, 6, 6, 0, 0, 10), new CourseEnrolmentStats(b, 4, 4, 0, 0, 20)));
        when(courseApi.findCourses(any())).thenReturn(Map.of(a, new CourseRef(a, "A", "PUBLISHED", null, null, null)));

        var d = service.dashboard();

        assertEquals(List.of(a), d.courses().stream().map(c -> c.courseId()).toList());
    }

    @Test
    void withoutEnrolmentsEveryFigureIsZero() {
        when(learningApi.platformStats(any())).thenReturn(new PlatformEnrolmentStats(0, 0, 0, 0));
        when(learningApi.allCourseStats()).thenReturn(List.of());

        var d = service.dashboard();

        assertTrue(d.courses().isEmpty());
        assertEquals(0.0, d.figures().averageCompletionRate());
    }
}
