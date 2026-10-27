package com.project.online_platform.course.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import com.project.online_platform.course.dto.request.CreateLessonRequest;
import com.project.online_platform.course.dto.request.CreateSectionRequest;
import com.project.online_platform.course.dto.request.ReorderRequest;
import com.project.online_platform.course.dto.request.UpdateLessonRequest;
import com.project.online_platform.course.dto.request.UpdateSectionRequest;
import com.project.online_platform.course.dto.response.SectionResponse;
import com.project.online_platform.course.entity.ContentType;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.entity.Lesson;
import com.project.online_platform.course.entity.Section;
import com.project.online_platform.course.repository.LessonRepository;
import com.project.online_platform.course.repository.SectionRepository;
import com.project.online_platform.shared.error.ApiException;

/** UC-CRS-04 Organise chapters and lessons, UC-CRS-05 Manage lesson materials. */
class CourseContentServiceTest {

    private final CourseAccess access = mock(CourseAccess.class);
    private final SectionRepository sections = mock(SectionRepository.class);
    private final LessonRepository lessons = mock(LessonRepository.class);
    private final CourseContentService service = new CourseContentService(access, sections, lessons);

    private final UUID owner = UUID.randomUUID();
    private final UUID courseId = UUID.randomUUID();
    private final Course course = new Course();

    @BeforeEach
    void setUp() {
        course.setId(courseId);
        course.setInstructorId(owner);
        course.setStatus(CourseStatus.DRAFT);
        when(access.requireEditable(courseId, owner)).thenReturn(course);
        when(access.requireOwned(courseId, owner)).thenReturn(course);
    }

    private Section section(int position) {
        Section section = new Section();
        section.setId(UUID.randomUUID());
        section.setCourse(course);
        section.setTitle("Chapter " + position);
        section.setPosition(position);
        return section;
    }

    private Lesson lesson(Section section, int position) {
        Lesson lesson = new Lesson();
        lesson.setId(UUID.randomUUID());
        lesson.setSection(section);
        lesson.setTitle("Lesson " + position);
        lesson.setContentType(ContentType.TEXT);
        lesson.setContent("content");
        lesson.setPosition(position);
        return lesson;
    }

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    @Test
    void createSectionAppendsAtTheEnd() {
        when(sections.findMaxPosition(courseId)).thenReturn(2);
        when(sections.save(any(Section.class))).thenAnswer(inv -> {
            Section saved = inv.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        SectionResponse response = service.createSection(owner, courseId,
                new CreateSectionRequest("  Chapter  ", "  description  "));

        assertEquals("Chapter", response.title());
        assertEquals("description", response.description());
        assertEquals(3, response.position());
    }

    @Test
    void updateSectionPatchesOnlyProvidedFields() {
        Section section = section(1);
        when(sections.findByIdAndCourseId(section.getId(), courseId)).thenReturn(Optional.of(section));
        when(sections.save(any(Section.class))).thenAnswer(inv -> inv.getArgument(0));
        when(lessons.findBySectionIdOrderByPositionAsc(section.getId())).thenReturn(List.of());

        SectionResponse response = service.updateSection(owner, courseId, section.getId(),
                new UpdateSectionRequest("  New chapter  ", " "));

        assertEquals("New chapter", response.title());
        assertNull(response.description());
        assertEquals(1, response.position());
    }

    @Test
    void sectionWithLessonsCannotBeDeleted() {
        Section section = section(1);
        when(sections.findByIdAndCourseId(section.getId(), courseId)).thenReturn(Optional.of(section));
        when(lessons.countBySectionId(section.getId())).thenReturn(1L);

        assertCode("SECTION_NOT_EMPTY", () -> service.deleteSection(owner, courseId, section.getId()));
        verify(sections, never()).delete(any(Section.class));
    }

    @Test
    void emptySectionCanBeDeleted() {
        Section section = section(1);
        when(sections.findByIdAndCourseId(section.getId(), courseId)).thenReturn(Optional.of(section));
        when(lessons.countBySectionId(section.getId())).thenReturn(0L);

        service.deleteSection(owner, courseId, section.getId());

        verify(sections).delete(section);
    }

    @Test
    void reorderSectionsRewritesPositionsAndRejectsIncompleteOrders() {
        Section first = section(1);
        Section second = section(2);
        when(sections.findByCourseIdOrderByPositionAsc(courseId)).thenReturn(List.of(first, second));
        when(lessons.findForCourse(courseId)).thenReturn(List.of());

        List<SectionResponse> result = service.reorderSections(owner, courseId,
                new ReorderRequest(List.of(second.getId(), first.getId())));

        assertEquals(2, result.size());
        assertEquals(2, first.getPosition());
        assertEquals(1, second.getPosition());
        verify(sections, times(2)).flush();

        assertCode("VALIDATION_ERROR", () -> service.reorderSections(owner, courseId,
                new ReorderRequest(List.of(first.getId()))));
        assertCode("VALIDATION_ERROR", () -> service.reorderSections(owner, courseId,
                new ReorderRequest(List.of(first.getId(), first.getId()))));
    }

    @Test
    void createVideoLessonRequiresUrlAndDuration() {
        Section section = section(1);
        when(sections.findByIdAndCourseId(section.getId(), courseId)).thenReturn(Optional.of(section));

        assertCode("VALIDATION_ERROR", () -> service.createLesson(owner, courseId, section.getId(),
                new CreateLessonRequest("Video", null, ContentType.VIDEO, null, null, 100)));
        assertCode("VALIDATION_ERROR", () -> service.createLesson(owner, courseId, section.getId(),
                new CreateLessonRequest("Video", null, ContentType.VIDEO, "https://video", null, null)));
        verify(lessons, never()).save(any(Lesson.class));
    }

    @Test
    void createLessonAppendsAtTheEndOfTheSection() {
        Section section = section(1);
        when(sections.findByIdAndCourseId(section.getId(), courseId)).thenReturn(Optional.of(section));
        when(lessons.findMaxPosition(section.getId())).thenReturn(4);
        when(lessons.save(any(Lesson.class))).thenAnswer(inv -> {
            Lesson saved = inv.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        SectionResponse.LessonResponse response = service.createLesson(owner, courseId, section.getId(),
                new CreateLessonRequest("  Video lesson  ", null, ContentType.VIDEO,
                        "https://video", null, 120));

        assertEquals("Video lesson", response.title());
        assertEquals(ContentType.VIDEO, response.contentType());
        assertEquals(5, response.position());
        assertEquals(120, response.durationSeconds());
    }

    @Test
    void createTextLessonRequiresContent() {
        Section section = section(1);
        when(sections.findByIdAndCourseId(section.getId(), courseId)).thenReturn(Optional.of(section));

        assertCode("VALIDATION_ERROR", () -> service.createLesson(owner, courseId, section.getId(),
                new CreateLessonRequest("Text", null, ContentType.TEXT, null, null, null)));

        when(lessons.findMaxPosition(section.getId())).thenReturn(0);
        when(lessons.save(any(Lesson.class))).thenAnswer(inv -> {
            Lesson saved = inv.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });
        SectionResponse.LessonResponse response = service.createLesson(owner, courseId, section.getId(),
                new CreateLessonRequest("Text", null, ContentType.TEXT, null, "  body  ", null));
        assertEquals("  body  ", response.content());
        assertEquals(1, response.position());
    }

    @Test
    void updateLessonPatchesOnlyProvidedFieldsAndValidatesTheResult() {
        Section section = section(1);
        Lesson lesson = lesson(section, 2);
        when(sections.findByIdAndCourseId(section.getId(), courseId)).thenReturn(Optional.of(section));
        when(lessons.findByIdAndSectionId(lesson.getId(), section.getId())).thenReturn(Optional.of(lesson));
        when(lessons.save(any(Lesson.class))).thenAnswer(inv -> inv.getArgument(0));

        SectionResponse.LessonResponse response = service.updateLesson(owner, courseId, section.getId(),
                lesson.getId(), new UpdateLessonRequest("  New title  ", null, null, null, null, null));

        assertEquals("New title", response.title());
        assertEquals(ContentType.TEXT, response.contentType());
        assertEquals("content", response.content());
        assertEquals(2, response.position());

        assertCode("VALIDATION_ERROR", () -> service.updateLesson(owner, courseId, section.getId(),
                lesson.getId(), new UpdateLessonRequest(null, null, ContentType.DOCUMENT, null, null, null)));
    }

    @Test
    void deleteLessonChecksItBelongsToTheSection() {
        Section section = section(1);
        Lesson lesson = lesson(section, 1);
        when(sections.findByIdAndCourseId(section.getId(), courseId)).thenReturn(Optional.of(section));
        when(lessons.findByIdAndSectionId(lesson.getId(), section.getId())).thenReturn(Optional.of(lesson));

        service.deleteLesson(owner, courseId, section.getId(), lesson.getId());

        verify(lessons).delete(lesson);
    }

    @Test
    void reorderLessonsRewritesPositionsAndRejectsForeignIds() {
        Section section = section(1);
        Lesson first = lesson(section, 1);
        Lesson second = lesson(section, 2);
        when(sections.findByIdAndCourseId(section.getId(), courseId)).thenReturn(Optional.of(section));
        when(lessons.findBySectionIdOrderByPositionAsc(section.getId())).thenReturn(List.of(first, second));

        List<SectionResponse.LessonResponse> result = service.reorderLessons(owner, courseId, section.getId(),
                new ReorderRequest(List.of(second.getId(), first.getId())));

        assertEquals(2, result.size());
        assertEquals(second.getId(), result.get(0).id());
        assertEquals(2, first.getPosition());
        assertEquals(1, second.getPosition());
        verify(lessons, times(2)).flush();

        assertCode("VALIDATION_ERROR", () -> service.reorderLessons(owner, courseId, section.getId(),
                new ReorderRequest(List.of(first.getId(), UUID.randomUUID()))));
    }

    @Test
    void listSectionsIncludesLessonsInOrder() {
        Section section = section(1);
        Lesson lesson = lesson(section, 1);
        when(sections.findByCourseIdOrderByPositionAsc(courseId)).thenReturn(List.of(section));
        when(lessons.findForCourse(courseId)).thenReturn(List.of(lesson));

        List<SectionResponse> result = service.listSections(owner, courseId);

        assertEquals(1, result.size());
        assertEquals(1, result.get(0).lessons().size());
        assertEquals(lesson.getId(), result.get(0).lessons().get(0).id());
    }
}
