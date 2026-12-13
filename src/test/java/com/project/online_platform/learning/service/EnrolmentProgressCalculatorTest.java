package com.project.online_platform.learning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.project.online_platform.learning.LearningTestStore;
import com.project.online_platform.learning.entity.LessonProgressEntity;

/** FR-LRN-13: a completed lesson that is no longer in the course is not counted, in lists as in one view. */
class EnrolmentProgressCalculatorTest {

    private final LearningTestStore s = new LearningTestStore();

    private UUID enrol() {
        LearningSettings settings = new LearningSettings(false, 90);
        LearningContextLoader loader = new LearningContextLoader(s.enrolments, s.progress, s.courseApi, settings, s.policy);
        new EnrolmentService(s.enrolments, loader, s.calculator, s.courseApi, s.publisher, s.clock).enrol(s.learner,
                false, s.course);
        return s.enrolmentRows.get(0).getId();
    }

    private void complete(UUID enrolmentId, UUID lessonId) {
        LessonProgressEntity p = LessonProgressEntity.start(enrolmentId, lessonId);
        p.markCompleted(LearningTestStore.NOW);
        s.progressRows.add(p);
    }

    @Test
    void countsOnlyLessonsThatAreStillInTheCourse() {
        UUID enrolmentId = enrol();
        complete(enrolmentId, s.l1Video);
        complete(enrolmentId, s.l2Text);
        complete(enrolmentId, UUID.randomUUID()); // a lesson the instructor has since removed

        var progress = s.calculator.of(s.enrolmentRows.get(0));
        assertEquals(2, progress.completedLessons());
        assertEquals(4, progress.totalLessons());
        assertEquals(50, progress.percent());
    }

    @Test
    void noCompletedLessonMeansZero() {
        enrol();
        var progress = s.calculator.of(s.enrolmentRows.get(0));
        assertEquals(0, progress.completedLessons());
        assertEquals(0, progress.percent());
    }
}
