package com.project.online_platform.learning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import com.project.online_platform.learning.EnrolmentStatus;
import com.project.online_platform.learning.LearningEvents;
import com.project.online_platform.learning.LearningTestStore;
import com.project.online_platform.learning.dto.request.SavePositionRequest;
import com.project.online_platform.learning.dto.response.ResumeResponse;
import com.project.online_platform.learning.service.StudyService.PositionMode;
import com.project.online_platform.shared.error.ApiException;

/** UC-LRN-03 Study a lesson, UC-LRN-04 Save and resume position, UC-LRN-05 Complete lessons and track progress. */
class StudyServiceTest {

    private final LearningTestStore s = new LearningTestStore();

    private StudyService study(boolean sequential) {
        LearningSettings settings = new LearningSettings(sequential, 90);
        LearningContextLoader loader = new LearningContextLoader(s.enrolments, s.progress, s.courseApi, settings, s.policy);
        new EnrolmentService(s.enrolments, loader, s.calculator, s.courseApi, s.publisher, s.clock).enrol(s.learner, false, s.course);
        return new StudyService(loader, s.progress, s.courseApi, settings, s.publisher, s.clock);
    }

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    private static SavePositionRequest seconds(int sec) {
        return new SavePositionRequest(sec, null, null);
    }

    @Test
    void lessonAccessRules() {
        StudyService study = study(false);
        assertCode("NOT_ENROLLED", () -> study.openLesson(UUID.randomUUID(), s.course, s.l1Video));
        assertCode("LESSON_NOT_FOUND", () -> study.openLesson(s.learner, s.course, UUID.randomUUID()));
        assertEquals(LessonState.NOT_STARTED, study.openLesson(s.learner, s.course, s.l4Text).state());
    }

    @Test
    void sequentialUnlockWhenTurnedOn() {
        StudyService study = study(true);
        ApiException ex = assertThrows(ApiException.class, () -> study.openLesson(s.learner, s.course, s.l3Document));
        assertEquals("LESSON_LOCKED", ex.getCode());
        assertEquals(s.l1Video, ex.getProperties().get("nextRequiredLessonId"));
    }

    @Test
    void videoNeedsNinetyPercentAndCompletesItself() {
        StudyService study = study(false);
        study.savePosition(s.learner, s.course, s.l1Video, seconds(300), PositionMode.LATEST);
        assertCode("COMPLETION_THRESHOLD_NOT_MET", () -> study.complete(s.learner, s.course, s.l1Video, null));
        var res = study.savePosition(s.learner, s.course, s.l1Video, seconds(545), PositionMode.LATEST);
        assertEquals(LessonState.COMPLETED, res.state());
        assertEquals(25, res.courseProgress().percent());
    }

    @Test
    void documentReadToNinetyPercentCompletesItself() {
        StudyService study = study(false);
        var res = study.savePosition(s.learner, s.course, s.l3Document, new SavePositionRequest(null, 92, null),
                PositionMode.LATEST);
        assertEquals(LessonState.COMPLETED, res.state());
    }

    @Test
    void slidesAreReadToNinetyPercentLikeADocument() {
        UUID slides = UUID.randomUUID();
        var withSlides = new java.util.ArrayList<>(s.lessons);
        withSlides.add(new com.project.online_platform.course.LessonRef(slides, s.course, s.chapter2, "Going further",
                2, 3, "Slides", "SLIDES", null));
        org.mockito.Mockito.when(s.courseApi.findOrderedLessons(org.mockito.ArgumentMatchers.any()))
                .thenReturn(withSlides);
        StudyService study = study(false);
        var before = study.savePosition(s.learner, s.course, slides, new SavePositionRequest(null, 50, null),
                PositionMode.LATEST);
        assertEquals(LessonState.IN_PROGRESS, before.state());
        var after = study.savePosition(s.learner, s.course, slides, new SavePositionRequest(null, 92, null),
                PositionMode.LATEST);
        assertEquals(LessonState.COMPLETED, after.state());
    }

    @Test
    void positionWithoutValueIsRejected() {
        StudyService study = study(false);
        assertCode("VALIDATION_ERROR", () -> study.savePosition(s.learner, s.course, s.l1Video,
                new SavePositionRequest(null, null, null), PositionMode.LATEST));
    }

    @Test
    void lastLessonCompletesTheCourse() {
        StudyService study = study(false);
        study.savePosition(s.learner, s.course, s.l1Video, seconds(600), PositionMode.LATEST);
        study.complete(s.learner, s.course, s.l2Text, null);
        study.complete(s.learner, s.course, s.l3Document, null);
        var res = study.complete(s.learner, s.course, s.l4Text, null);
        assertEquals(100, res.courseProgress().percent());
        assertEquals(EnrolmentStatus.COMPLETED, res.courseProgress().status());
        assertNull(res.nextLessonId());
        assertEquals(1, s.eventsOf(LearningEvents.CourseCompleted.class));
    }

    @Test
    void completingTwiceChangesNothing() {
        StudyService study = study(false);
        var first = study.complete(s.learner, s.course, s.l2Text, null);
        var second = study.complete(s.learner, s.course, s.l2Text, null);
        assertEquals(first.completedAt(), second.completedAt());
        assertEquals(1, s.eventsOf(LearningEvents.LessonCompleted.class));
    }

    @Test
    void resume() {
        StudyService study = study(false);
        ResumeResponse start = study.resume(s.learner, s.course);
        assertEquals(ResumeResponse.Reason.NOT_STARTED, start.reason());
        assertEquals(s.l1Video, start.lessonId());

        study.savePosition(s.learner, s.course, s.l2Text, new SavePositionRequest(null, 60, null), PositionMode.LATEST);
        ResumeResponse later = study.resume(s.learner, s.course);
        assertEquals(ResumeResponse.Reason.LAST_LESSON, later.reason());
        assertEquals(s.l2Text, later.lessonId());
        assertEquals(60, later.positionPercent());
    }

    @Test
    void deviceClockAheadOfServerIsCutToNow() {
        StudyService study = study(false);
        assertTrue(study.savePosition(s.learner, s.course, s.l1Video,
                new SavePositionRequest(10, null, LearningTestStore.NOW.plusSeconds(86_400)), PositionMode.LATEST).applied());
        assertTrue(study.savePosition(s.learner, s.course, s.l1Video,
                new SavePositionRequest(20, null, LearningTestStore.NOW), PositionMode.LATEST).applied());
    }

    @Test
    void outlineGroupsLessonsByChapter() {
        StudyService study = study(false);
        study.complete(s.learner, s.course, s.l2Text, null);
        var outline = study.outline(s.learner, s.course);
        assertEquals(2, outline.chapters().size());
        assertEquals(1, outline.chapters().get(0).completedLessons());
        assertEquals(25, outline.progress().percent());
    }
}
