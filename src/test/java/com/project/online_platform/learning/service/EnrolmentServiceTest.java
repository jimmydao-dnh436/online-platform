package com.project.online_platform.learning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import com.project.online_platform.learning.EnrolmentStatus;
import com.project.online_platform.learning.LearningEvents;
import com.project.online_platform.learning.LearningTestStore;
import com.project.online_platform.shared.error.ApiException;

/** UC-LRN-01 Enrol in or leave a course. */
class EnrolmentServiceTest {

    private final LearningTestStore s = new LearningTestStore();
    private final LearningSettings settings = new LearningSettings(false, 90);
    private final LearningContextLoader loader = new LearningContextLoader(s.enrolments, s.progress, s.courseApi, settings, s.policy);
    private final EnrolmentService service = new EnrolmentService(s.enrolments, loader, s.calculator, s.courseApi, s.publisher, s.clock);
    private final StudyService study = new StudyService(loader, s.progress, s.courseApi, settings, s.publisher, s.clock);

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    @Test
    void enrolCreatesActiveEnrolment() {
        var result = service.enrol(s.learner, false, s.course);
        assertTrue(result.created());
        assertEquals(EnrolmentStatus.ACTIVE, result.enrolment().status());
        assertEquals(4, result.enrolment().totalLessons());
        assertEquals(1, s.eventsOf(LearningEvents.Enrolled.class));
    }

    @Test
    void enrolmentRules() {
        assertCode("ENROLMENT_FORBIDDEN", () -> service.enrol(s.learner, true, s.course));
        assertCode("COURSE_TEAM_CANNOT_ENROL", () -> service.enrol(s.owner, false, s.course));
        assertCode("COURSE_NOT_PUBLISHED", () -> service.enrol(s.learner, false, s.draftCourse));
        assertCode("COURSE_NOT_FOUND", () -> service.enrol(s.learner, false, UUID.randomUUID()));
        service.enrol(s.learner, false, s.course);
        assertCode("ALREADY_ENROLLED", () -> service.enrol(s.learner, false, s.course));
    }

    @Test
    void leavingAndComingBackKeepsProgress() {
        service.enrol(s.learner, false, s.course);
        study.complete(s.learner, s.course, s.l2Text, null);
        service.leave(s.learner, s.course);
        assertCode("ENROLMENT_NOT_FOUND", () -> service.get(s.learner, s.course));
        assertCode("NOT_ENROLLED", () -> study.outline(s.learner, s.course));

        var back = service.enrol(s.learner, false, s.course);
        assertFalse(back.created());
        assertEquals(1, back.enrolment().completedLessons());
        assertEquals(25, back.enrolment().progressPercent());
    }

    @Test
    void completedCourseCannotBeLeft() {
        service.enrol(s.learner, false, s.course);
        study.savePosition(s.learner, s.course, s.l1Video,
                new com.project.online_platform.learning.dto.request.SavePositionRequest(600, null, null),
                StudyService.PositionMode.LATEST);
        study.complete(s.learner, s.course, s.l2Text, null);
        study.complete(s.learner, s.course, s.l3Document, null);
        study.complete(s.learner, s.course, s.l4Text, null);
        assertCode("ENROLMENT_COMPLETED", () -> service.leave(s.learner, s.course));
    }

    @Test
    void myCoursesRejectsTheDroppedTab() {
        assertCode("VALIDATION_ERROR", () -> service.myCourses(s.learner, EnrolmentStatus.DROPPED, null));
    }
}
