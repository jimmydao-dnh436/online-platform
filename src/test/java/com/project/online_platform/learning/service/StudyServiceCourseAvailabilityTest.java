package com.project.online_platform.learning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;

import com.project.online_platform.course.CourseRef;
import com.project.online_platform.learning.LearningTestStore;
import com.project.online_platform.learning.dto.request.SavePositionRequest;
import com.project.online_platform.learning.service.StudyService.PositionMode;
import com.project.online_platform.shared.error.ApiException;

/**
 * A course that is no longer PUBLISHED (hidden by an administrator or back to DRAFT) stops lesson reading and progress
 * writes for learners who are already enrolled, while the read-only screens that show the state keep working.
 */
class StudyServiceCourseAvailabilityTest {

    private final LearningTestStore s = new LearningTestStore();
    private StudyService study;

    @BeforeEach
    void enrolLearner() {
        LearningSettings settings = new LearningSettings(false, 90);
        LearningContextLoader loader = new LearningContextLoader(s.enrolments, s.progress, s.courseApi, settings, s.policy);
        new EnrolmentService(s.enrolments, loader, s.calculator, s.courseApi, s.publisher, s.clock).enrol(s.learner, false, s.course);
        study = new StudyService(loader, s.progress, s.courseApi, settings, s.publisher, s.clock);
    }

    private void courseIs(String visibility) {
        // doReturn: the store's existing answer must not run (it rejects a null argument) while the stub is replaced.
        doReturn(Optional.of(new CourseRef(s.course, "Java Spring Boot", visibility, s.owner, "Owner", null)))
                .when(s.courseApi).findCourse(any());
    }

    private static void assertNotAvailable(Executable call) {
        ApiException e = assertThrows(ApiException.class, call);
        assertEquals("COURSE_NOT_AVAILABLE", e.getCode());
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = { "HIDDEN", "DRAFT" })
    void openingALessonOfAnUnavailableCourseIsRefused(String visibility) {
        courseIs(visibility);

        assertNotAvailable(() -> study.openLesson(s.learner, s.course, s.l1Video));
    }

    @ParameterizedTest
    @ValueSource(strings = { "HIDDEN", "DRAFT" })
    void savingAPositionInAnUnavailableCourseIsRefused(String visibility) {
        courseIs(visibility);

        assertNotAvailable(() -> study.savePosition(s.learner, s.course, s.l1Video,
                new SavePositionRequest(30, null, null), PositionMode.LATEST));
    }

    @ParameterizedTest
    @ValueSource(strings = { "HIDDEN", "DRAFT" })
    void completingALessonOfAnUnavailableCourseIsRefused(String visibility) {
        courseIs(visibility);

        assertNotAvailable(() -> study.complete(s.learner, s.course, s.l2Text, null));
        assertEquals(0, s.progressRows.size());
    }

    @Test
    void aCourseThatNoLongerExistsIsUnavailableToo() {
        doReturn(Optional.empty()).when(s.courseApi).findCourse(any());

        assertNotAvailable(() -> study.openLesson(s.learner, s.course, s.l1Video));
    }

    @Test
    void aLearnerWhoIsNotEnrolledStillGetsNotEnrolledBeforeTheCourseState() {
        courseIs("HIDDEN");

        ApiException e = assertThrows(ApiException.class,
                () -> study.openLesson(UUID.randomUUID(), s.course, s.l1Video));

        assertEquals("NOT_ENROLLED", e.getCode());
    }

    @Test
    void outlineProgressAndResumeStayReadableSoTheLearnerSeesTheState() {
        courseIs("HIDDEN");

        assertNotNull(study.outline(s.learner, s.course));
        assertNotNull(study.progress(s.learner, s.course));
        assertNotNull(study.resume(s.learner, s.course));
    }

    @Test
    void aRestoredCourseCanBeStudiedAgain() {
        courseIs("HIDDEN");
        assertNotAvailable(() -> study.openLesson(s.learner, s.course, s.l1Video));

        courseIs("PUBLISHED");

        assertEquals(s.l1Video, study.openLesson(s.learner, s.course, s.l1Video).lessonId());
        study.complete(s.learner, s.course, s.l2Text, null);
        assertEquals(1, s.progressRows.size());
    }
}
