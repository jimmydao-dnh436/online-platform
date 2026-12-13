package com.project.online_platform.learning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.project.online_platform.learning.CourseEnrolmentStats;
import com.project.online_platform.learning.EnrolmentStatus;

class LearningQueryServiceTest {

    @Test
    void aggregatesRowsPerCourse() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        List<CourseEnrolmentStats> stats = LearningQueryService.aggregate(List.of(
                new Object[] { a, EnrolmentStatus.ACTIVE, 40L },
                new Object[] { a, EnrolmentStatus.COMPLETED, 18L },
                new Object[] { a, EnrolmentStatus.DROPPED, 6L },
                new Object[] { b, EnrolmentStatus.DROPPED, 2L }), Map.of(a, 52));
        CourseEnrolmentStats first = stats.get(0);
        assertEquals(64, first.total());
        assertEquals(18.0 / 64, first.completionRate(), 1e-9, "BR-ADM-03: completed / all enrolments");
        assertEquals(52, first.averageProgressPercent());
        assertEquals(0.0, stats.get(1).completionRate());
    }
}
