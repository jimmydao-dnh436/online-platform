package com.project.online_platform.learning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.project.online_platform.course.LessonMaterial;
import com.project.online_platform.learning.LearningTestStore;
import com.project.online_platform.learning.dto.response.LessonViewResponse;
import com.project.online_platform.shared.error.ApiException;

/** FR-LRN-05: the lesson page carries the material the instructor added, and only for a learner who may study. */
class StudyServiceLessonMaterialTest {

    private final LearningTestStore s = new LearningTestStore();

    private StudyService study(boolean sequential) {
        LearningSettings settings = new LearningSettings(sequential, 90);
        LearningContextLoader loader = new LearningContextLoader(s.enrolments, s.progress, s.courseApi, settings, s.policy);
        new EnrolmentService(s.enrolments, loader, s.calculator, s.courseApi, s.publisher, s.clock).enrol(s.learner, false, s.course);
        return new StudyService(loader, s.progress, s.courseApi, settings, s.publisher, s.clock);
    }

    @Test
    void anEnrolledLearnerOpeningAVideoLessonGetsItsUrl() {
        s.materials.put(s.l1Video, new LessonMaterial(s.l1Video, s.course, "https://cdn.example.test/setup.mp4", null));

        LessonViewResponse view = study(false).openLesson(s.learner, s.course, s.l1Video);

        assertThat(view.contentUrl()).isEqualTo("https://cdn.example.test/setup.mp4");
        assertThat(view.content()).isNull();
    }

    @Test
    void anEnrolledLearnerOpeningATextLessonGetsItsBody() {
        s.materials.put(s.l2Text, new LessonMaterial(s.l2Text, s.course, null, "Line one\nLine two"));

        LessonViewResponse view = study(false).openLesson(s.learner, s.course, s.l2Text);

        assertThat(view.content()).isEqualTo("Line one\nLine two");
        assertThat(view.contentUrl()).isNull();
    }

    @Test
    void aDocumentLessonCanCarryBothALinkAndInlineText() {
        s.materials.put(s.l3Document,
                new LessonMaterial(s.l3Document, s.course, "https://docs.example.test/a.pdf", "Summary"));

        LessonViewResponse view = study(false).openLesson(s.learner, s.course, s.l3Document);

        assertThat(view.contentUrl()).isEqualTo("https://docs.example.test/a.pdf");
        assertThat(view.content()).isEqualTo("Summary");
    }

    @Test
    void aLessonWithoutMaterialHasNullUrlAndContent() {
        LessonViewResponse view = study(false).openLesson(s.learner, s.course, s.l4Text);

        assertThat(view.contentUrl()).isNull();
        assertThat(view.content()).isNull();
        assertThat(view.title()).isEqualTo("Testing");
    }

    @Test
    void theMaterialIsNotReadForAUserWhoIsNotEnrolled() {
        StudyService study = study(false);

        assertThatThrownBy(() -> study.openLesson(UUID.randomUUID(), s.course, s.l1Video))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("NOT_ENROLLED"));

        verify(s.courseApi, never()).findLessonMaterial(any(), any());
    }

    @Test
    void theMaterialIsNotReadForALessonThatIsLockedOrNotInTheCourse() {
        StudyService study = study(true);

        assertThatThrownBy(() -> study.openLesson(s.learner, s.course, s.l3Document))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("LESSON_LOCKED"));
        assertThatThrownBy(() -> study.openLesson(s.learner, s.course, UUID.randomUUID()))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("LESSON_NOT_FOUND"));

        verify(s.courseApi, never()).findLessonMaterial(any(), any());
    }

    @Test
    void outlineResumeAndProgressNeverLoadLessonMaterial() {
        StudyService study = study(false);

        study.outline(s.learner, s.course);
        study.resume(s.learner, s.course);
        study.progress(s.learner, s.course);

        verify(s.courseApi, never()).findLessonMaterial(any(), any());
    }
}
