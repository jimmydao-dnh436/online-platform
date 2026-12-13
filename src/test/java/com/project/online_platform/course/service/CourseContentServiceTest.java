package com.project.online_platform.course.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;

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
import com.project.online_platform.shared.security.rbac.Permission;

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
        // Writes take the row lock; the read path (listSections) does not.
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_CONTENT_UPDATE)).thenReturn(course);
        when(access.requirePermission(courseId, owner, Permission.COURSE_CONTENT_UPDATE)).thenReturn(course);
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

    // ------------------------------------------------------------------ lock and DRAFT-only rule

    /** One call per write function, each against the same course, so every function is covered by the same test. */
    private Map<String, Executable> allWrites() {
        UUID sectionId = UUID.randomUUID();
        UUID lessonId = UUID.randomUUID();
        Map<String, Executable> writes = new LinkedHashMap<>();
        writes.put("createSection", () -> service.createSection(owner, courseId,
                new CreateSectionRequest("Chapter", null)));
        writes.put("updateSection", () -> service.updateSection(owner, courseId, sectionId,
                new UpdateSectionRequest("Chapter", null)));
        writes.put("deleteSection", () -> service.deleteSection(owner, courseId, sectionId));
        writes.put("reorderSections", () -> service.reorderSections(owner, courseId,
                new ReorderRequest(List.of(sectionId))));
        writes.put("createLesson", () -> service.createLesson(owner, courseId, sectionId,
                new CreateLessonRequest("Text", null, ContentType.TEXT, null, "body", null)));
        writes.put("updateLesson", () -> service.updateLesson(owner, courseId, sectionId, lessonId,
                new UpdateLessonRequest("Title", null, null, null, null)));
        writes.put("deleteLesson", () -> service.deleteLesson(owner, courseId, sectionId, lessonId));
        writes.put("reorderLessons", () -> service.reorderLessons(owner, courseId, sectionId,
                new ReorderRequest(List.of(lessonId))));
        return writes;
    }

    @ParameterizedTest
    @EnumSource(value = CourseStatus.class, names = { "PUBLISHED", "HIDDEN" })
    void everyWriteIsRefusedWithContentLockedOnceTheCourseLeftDraft(CourseStatus status) {
        course.setStatus(status);

        allWrites().forEach((name, call) -> {
            ApiException error = assertThrows(ApiException.class, call, name);
            assertEquals("COURSE_CONTENT_LOCKED", error.getCode(), name);
            assertEquals(409, error.getStatus().value(), name);
        });

        // The refusal comes straight after the lock: nothing was read from or written to the content tables.
        verifyNoInteractions(sections, lessons);
    }

    @Test
    void everyWriteTakesTheCourseLockWithTheContentPermissionAndNeverTheReadOnlyCheck() throws Throwable {
        when(sections.save(any(Section.class))).thenAnswer(inv -> inv.getArgument(0));

        // Most calls end in a "not found" or validation error because the mocks hold no rows, which is fine here:
        // only the first step (which access check is used) is under test.
        for (Executable call : allWrites().values()) {
            try {
                call.execute();
            } catch (ApiException laterFailure) {
                // expected for the calls whose section or lesson does not exist in this mock set-up
            }
        }

        verify(access, times(8)).requirePermissionForUpdate(courseId, owner, Permission.COURSE_CONTENT_UPDATE);
        verify(access, never()).requirePermission(any(), any(), any());
    }

    @Test
    void theLockIsTakenBeforeAnyContentRowIsRead() {
        when(sections.findMaxPosition(courseId)).thenReturn(0);
        when(sections.save(any(Section.class))).thenAnswer(inv -> inv.getArgument(0));

        service.createSection(owner, courseId, new CreateSectionRequest("Chapter", null));

        // Position = max + 1 is only safe when the max is read after the course lock is held.
        InOrder order = inOrder(access, sections);
        order.verify(access).requirePermissionForUpdate(courseId, owner, Permission.COURSE_CONTENT_UPDATE);
        order.verify(sections).findMaxPosition(courseId);
    }

    @Test
    void aStrangerOrAssistantRefusedByTheAccessCheckNeverReachesTheContentTables() {
        when(access.requirePermissionForUpdate(courseId, owner, Permission.COURSE_CONTENT_UPDATE))
                .thenThrow(com.project.online_platform.course.exception.CourseErrors.forbidden());

        allWrites().forEach((name, call) -> assertEquals("COURSE_FORBIDDEN",
                assertThrows(ApiException.class, call, name).getCode(), name));
        verifyNoInteractions(sections, lessons);
    }

    @ParameterizedTest
    @EnumSource(CourseStatus.class)
    void listingTheOutlineStaysAllowedInEveryStatusAndTakesNoLock(CourseStatus status) {
        course.setStatus(status);
        when(sections.findByCourseIdOrderByPositionAsc(courseId)).thenReturn(List.of());
        when(lessons.findForCourse(courseId)).thenReturn(List.of());

        assertEquals(0, service.listSections(owner, courseId).size());

        verify(access).requirePermission(courseId, owner, Permission.COURSE_CONTENT_UPDATE);
        verify(access, never()).requirePermissionForUpdate(any(), any(), any());
    }

    // ------------------------------------------------------------------ PATCH lesson

    private Lesson storedLesson(ContentType type, String url, String content, Integer duration) {
        Section section = section(1);
        Lesson lesson = lesson(section, 1);
        lesson.setContentType(type);
        lesson.setContentUrl(url);
        lesson.setContent(content);
        lesson.setDurationSeconds(duration);
        when(sections.findByIdAndCourseId(section.getId(), courseId)).thenReturn(Optional.of(section));
        when(lessons.findByIdAndSectionId(lesson.getId(), section.getId())).thenReturn(Optional.of(lesson));
        when(lessons.save(any(Lesson.class))).thenAnswer(inv -> inv.getArgument(0));
        return lesson;
    }

    private SectionResponse.LessonResponse patch(Lesson lesson, UpdateLessonRequest request) {
        return service.updateLesson(owner, courseId, lesson.getSection().getId(), lesson.getId(), request);
    }

    @Test
    void patchWithOnlyATitleKeepsEveryStoredMaterialField() {
        Lesson lesson = storedLesson(ContentType.VIDEO, "https://cdn.example.com/v.mp4", "notes", 90);

        SectionResponse.LessonResponse response = patch(lesson,
                new UpdateLessonRequest("  New title  ", null, null, null, null));

        assertEquals("New title", response.title());
        assertEquals("https://cdn.example.com/v.mp4", lesson.getContentUrl());
        assertEquals("notes", lesson.getContent());
        assertEquals(90, lesson.getDurationSeconds());
        assertEquals(1, lesson.getPosition());
    }

    @Test
    void patchReplacesUrlContentAndDurationWhenTheyAreSent() {
        Lesson lesson = storedLesson(ContentType.VIDEO, "https://cdn.example.com/old.mp4", null, 90);

        patch(lesson, new UpdateLessonRequest(null, "  about  ", "  https://cdn.example.com/new.mp4  ",
                "  keep my spaces  ", 120));

        assertEquals("about", lesson.getDescription());
        assertEquals("https://cdn.example.com/new.mp4", lesson.getContentUrl());
        // Text content is stored as typed (only a blank value is turned into null).
        assertEquals("  keep my spaces  ", lesson.getContent());
        assertEquals(120, lesson.getDurationSeconds());
    }

    @Test
    void aBlankValueClearsAnOptionalFieldAndNullDoesNot() {
        // A VIDEO may carry notes, which the type does not require, so they can be cleared.
        Lesson video = storedLesson(ContentType.VIDEO, "https://cdn.example.com/v.mp4", "notes", 90);
        patch(video, new UpdateLessonRequest(null, null, null, "   ", null));
        assertNull(video.getContent());
        assertEquals("https://cdn.example.com/v.mp4", video.getContentUrl());

        // A TEXT lesson may carry a link, which the type does not require either.
        Lesson text = storedLesson(ContentType.TEXT, "https://cdn.example.com/ref", "body", null);
        patch(text, new UpdateLessonRequest(null, null, "", null, null));
        assertNull(text.getContentUrl());
        assertEquals("body", text.getContent());
    }

    @Test
    void aPatchThatWouldLeaveTheLessonWithoutRequiredMaterialIsRejectedAndChangesNothing() {
        Lesson video = storedLesson(ContentType.VIDEO, "https://cdn.example.com/v.mp4", null, 90);
        assertCode("VALIDATION_ERROR", () -> patch(video, new UpdateLessonRequest("Changed", null, "  ", null, null)));
        assertEquals("https://cdn.example.com/v.mp4", video.getContentUrl());
        // The rejected patch must not leave its title behind on the managed entity.
        assertEquals("Lesson 1", video.getTitle());

        Lesson text = storedLesson(ContentType.TEXT, null, "body", null);
        assertCode("VALIDATION_ERROR", () -> patch(text, new UpdateLessonRequest(null, null, null, " \n ", null)));
        assertEquals("body", text.getContent());

        Lesson document = storedLesson(ContentType.DOCUMENT, "https://cdn.example.com/d.pdf", null, null);
        assertCode("VALIDATION_ERROR", () -> patch(document, new UpdateLessonRequest(null, null, "", null, null)));
        assertEquals("https://cdn.example.com/d.pdf", document.getContentUrl());

        Lesson slides = storedLesson(ContentType.SLIDES, "https://cdn.example.com/s.pdf", null, null);
        assertCode("VALIDATION_ERROR", () -> patch(slides, new UpdateLessonRequest(null, null, "", null, null)));
        assertEquals("https://cdn.example.com/s.pdf", slides.getContentUrl());

        verify(lessons, never()).save(any(Lesson.class));
    }

    @Test
    void aVideoNeedsAPositiveDurationInTheFinalState() {
        Lesson video = storedLesson(ContentType.VIDEO, "https://cdn.example.com/v.mp4", null, 90);

        // The request validation already forbids 0; the service re-checks because the final state is what counts.
        assertCode("VALIDATION_ERROR", () -> patch(video, new UpdateLessonRequest(null, null, null, null, 0)));
        assertEquals(90, video.getDurationSeconds());

        // A legacy VIDEO without a duration cannot be saved by an unrelated patch either: the final state is invalid.
        Lesson legacy = storedLesson(ContentType.VIDEO, "https://cdn.example.com/v.mp4", null, null);
        assertCode("VALIDATION_ERROR", () -> patch(legacy, new UpdateLessonRequest("Title", null, null, null, null)));
    }

    @Test
    void aPatchNeverChangesTheContentType() {
        Lesson lesson = storedLesson(ContentType.DOCUMENT, "https://cdn.example.com/d.pdf", null, null);

        SectionResponse.LessonResponse response = patch(lesson, new UpdateLessonRequest("T", "D",
                "https://cdn.example.com/e.pdf", "text that a DOCUMENT may carry", 30));

        assertEquals(ContentType.DOCUMENT, lesson.getContentType());
        assertEquals(ContentType.DOCUMENT, response.contentType());
    }

    @Test
    void aBlankTitleIsRejected() {
        Lesson lesson = storedLesson(ContentType.TEXT, null, "body", null);

        assertCode("VALIDATION_ERROR", () -> patch(lesson, new UpdateLessonRequest("   ", null, null, null, null)));
        assertEquals("Lesson 1", lesson.getTitle());
    }

    @Test
    void aLessonOfAnotherSectionIsNotFound() {
        Lesson lesson = storedLesson(ContentType.TEXT, null, "body", null);
        UUID otherSection = UUID.randomUUID();
        when(sections.findByIdAndCourseId(otherSection, courseId)).thenReturn(Optional.of(section(2)));

        assertCode("LESSON_NOT_FOUND", () -> service.updateLesson(owner, courseId, otherSection, lesson.getId(),
                new UpdateLessonRequest("T", null, null, null, null)));
    }

    // ------------------------------------------------------------------ material URL rule (create and patch)

    /** Not absolute, wrong scheme, no host or not a syntactically valid URI: all must be refused. */
    @ParameterizedTest
    @ValueSource(strings = { "javascript:alert(1)", "JAVASCRIPT:alert(1)", "data:text/html,hi", "file:///etc/passwd",
            "ftp://example.com/v.mp4", "/videos/v.mp4", "//cdn.example.com/v.mp4", "example.com/v.mp4",
            "http:///v.mp4", "https://", "https:example.com", "https://exa mple.com/v.mp4", "http://[::1",
            // User info can disguise the real host; a port outside 0-65535 is not a port.
            "https://trusted.example.com@evil.example/x", "http://user:pass@host/v.mp4", "http://@host/v.mp4",
            "https://example.com:65536/v.mp4", "https://example.com:99999999999/v.mp4" })
    void aBadMaterialUrlIsRejectedWhenCreatingAndWhenPatching(String url) {
        Section section = section(1);
        when(sections.findByIdAndCourseId(section.getId(), courseId)).thenReturn(Optional.of(section));
        Lesson lesson = storedLesson(ContentType.DOCUMENT, "https://cdn.example.com/d.pdf", null, null);

        assertCode("VALIDATION_ERROR", () -> service.createLesson(owner, courseId, section.getId(),
                new CreateLessonRequest("Doc", null, ContentType.DOCUMENT, url, null, null)));
        assertCode("VALIDATION_ERROR", () -> patch(lesson, new UpdateLessonRequest(null, null, url, null, null)));

        assertEquals("https://cdn.example.com/d.pdf", lesson.getContentUrl());
        verify(lessons, never()).save(any(Lesson.class));
    }

    @ParameterizedTest
    @ValueSource(strings = { "http://example.com/v.mp4", "https://cdn.example.com:8443/a/b.mp4?t=1#x",
            "HTTPS://Example.com/V.mp4", "http://192.168.0.10/v.mp4", "https://localhost/v.mp4",
            "https://example.com:65535/v.mp4", "https://example.com:0/v.mp4",
            // An @ after the path or in the query is not user info.
            "https://example.com/a@b", "https://example.com/v.mp4?next=user@host" })
    void anAbsoluteHttpOrHttpsUrlWithAHostIsAccepted(String url) {
        Lesson lesson = storedLesson(ContentType.DOCUMENT, "https://cdn.example.com/d.pdf", null, null);

        patch(lesson, new UpdateLessonRequest(null, null, url, null, null));

        assertEquals(url, lesson.getContentUrl());
    }

    @Test
    void aUrlOfExactly500CharactersIsAcceptedByTheService() {
        // The 500 limit itself is the request validation (@Size) and the column length; the service must not
        // reject a URL that fits both.
        String url = "https://example.com/" + "a".repeat(500 - "https://example.com/".length());
        assertEquals(500, url.length());
        Lesson lesson = storedLesson(ContentType.DOCUMENT, "https://cdn.example.com/d.pdf", null, null);

        patch(lesson, new UpdateLessonRequest(null, null, url, null, null));

        assertEquals(url, lesson.getContentUrl());
    }

    @Test
    void aBadUrlOnATextLessonIsRefusedToo() {
        Section section = section(1);
        when(sections.findByIdAndCourseId(section.getId(), courseId)).thenReturn(Optional.of(section));

        assertCode("VALIDATION_ERROR", () -> service.createLesson(owner, courseId, section.getId(),
                new CreateLessonRequest("Text", null, ContentType.TEXT, "javascript:alert(1)", "body", null)));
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
