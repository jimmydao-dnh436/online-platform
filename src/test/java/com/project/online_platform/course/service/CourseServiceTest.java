package com.project.online_platform.course.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import com.project.online_platform.course.dto.request.CreateCourseRequest;
import com.project.online_platform.course.dto.request.UpdateCourseRequest;
import com.project.online_platform.course.dto.response.CourseResponse;
import com.project.online_platform.course.dto.response.InstructorCourseItem;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.entity.Category;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.mapper.CourseMapper;
import com.project.online_platform.course.repository.CategoryRepository;
import com.project.online_platform.course.repository.CourseRepository;
import com.project.online_platform.course.repository.LessonRepository;
import com.project.online_platform.course.repository.SectionRepository;
import com.project.online_platform.shared.error.ApiException;

/** UC-CRS-03 Create and edit course, UC-CRS-06 Change visibility, UC-CRS-07 My courses. */
class CourseServiceTest {

    private final CourseRepository courses = org.mockito.Mockito.mock(CourseRepository.class);
    private final CategoryRepository categories = org.mockito.Mockito.mock(CategoryRepository.class);
    private final SectionRepository sections = org.mockito.Mockito.mock(SectionRepository.class);
    private final LessonRepository lessons = org.mockito.Mockito.mock(LessonRepository.class);
    private final CourseAccess access = new CourseAccess(courses);
    private final CourseService service = new CourseService(courses, categories, new CourseMapper(), access,
            sections, lessons);

    private final UUID owner = UUID.randomUUID();
    private final UUID otherUser = UUID.randomUUID();
    private Category category;

    @BeforeEach
    void setUp() {
        category = new Category();
        category.setId(1L);
        category.setTitle("Programming");
        category.setSlug("programming");
        category.setStatus(CategoryStatus.PUBLIC);
        when(categories.findById(1L)).thenReturn(Optional.of(category));
        when(courses.save(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private Course course(CourseStatus status) {
        Course course = new Course();
        course.setId(UUID.randomUUID());
        course.setTitle("Java");
        course.setSlug("java");
        course.setDescription("Description");
        course.setCategory(category);
        course.setInstructorId(owner);
        course.setStatus(status);
        course.setPrice(new BigDecimal("10.00"));
        return course;
    }

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    @Test
    void createCourseStartsAsDraftAndUsesUniqueSlug() {
        when(courses.existsBySlug("lap-trinh-java")).thenReturn(true);

        CourseResponse response = service.createCourse(owner, new CreateCourseRequest(
                "Lập trình Java", "Description", null, null, 1L, null));

        assertEquals(CourseStatus.DRAFT, response.status());
        assertEquals("lap-trinh-java-2", response.slug());
        assertEquals(BigDecimal.ZERO, response.price());
        assertEquals(owner, response.instructorId());
        assertEquals("Programming", response.categoryTitle());
    }

    @Test
    void createCourseRejectsMissingTitleAndUnavailableCategory() {
        assertCode("VALIDATION_ERROR", () -> service.createCourse(owner, new CreateCourseRequest(
                "  ", null, null, null, 1L, null)));

        category.setStatus(CategoryStatus.PRIVATE);
        assertCode("VALIDATION_ERROR", () -> service.createCourse(owner, new CreateCourseRequest(
                "Java", null, null, null, 1L, null)));

        when(categories.findById(99L)).thenReturn(Optional.empty());
        assertCode("CATEGORY_NOT_FOUND", () -> service.createCourse(owner, new CreateCourseRequest(
                "Java", null, null, null, 99L, null)));
    }

    @Test
    void updateCoursePatchesOnlyProvidedFields() {
        Course course = course(CourseStatus.DRAFT);
        when(courses.findById(course.getId())).thenReturn(Optional.of(course));

        CourseResponse response = service.updateCourse(owner, course.getId(), new UpdateCourseRequest(
                "  New title  ", "  new description  ", "", "", null, new BigDecimal("20.00")));

        assertEquals("New title", response.title());
        assertEquals("new description", response.description());
        assertNull(course.getRequirements());
        assertNull(course.getThumbnailUrl());
        assertEquals(new BigDecimal("20.00"), response.price());
    }

    @Test
    void onlyTheOwnerCanReadOrEditACourse() {
        Course course = course(CourseStatus.DRAFT);
        when(courses.findById(course.getId())).thenReturn(Optional.of(course));

        assertCode("COURSE_FORBIDDEN", () -> service.getCourse(otherUser, course.getId()));
        assertCode("COURSE_FORBIDDEN", () -> service.updateCourse(otherUser, course.getId(),
                new UpdateCourseRequest("Hacked", null, null, null, null, null)));
        assertCode("COURSE_NOT_FOUND", () -> service.getCourse(owner, UUID.randomUUID()));
    }

    @Test
    void pendingCourseCannotBeEdited() {
        Course course = course(CourseStatus.PENDING_APPROVAL);
        when(courses.findById(course.getId())).thenReturn(Optional.of(course));

        assertCode("COURSE_NOT_EDITABLE", () -> service.updateCourse(owner, course.getId(),
                new UpdateCourseRequest("New title", null, null, null, null, null)));
    }

    @Test
    void publishRequiresChapterAndLessonWithMaterial() {
        Course course = course(CourseStatus.DRAFT);
        when(courses.findById(course.getId())).thenReturn(Optional.of(course));
        when(sections.countByCourseId(course.getId())).thenReturn(0L);

        assertCode("COURSE_NOT_READY_TO_PUBLISH",
                () -> service.changeVisibility(owner, course.getId(), CourseStatus.PUBLISHED));

        when(sections.countByCourseId(course.getId())).thenReturn(1L);
        when(lessons.countWithMaterialByCourseId(course.getId())).thenReturn(0L);
        assertCode("COURSE_NOT_READY_TO_PUBLISH",
                () -> service.changeVisibility(owner, course.getId(), CourseStatus.PUBLISHED));
    }

    @Test
    void publishHideAndRestoreKeepTheFirstPublishedDate() {
        Course course = course(CourseStatus.DRAFT);
        course.setRejectedAt(LocalDateTime.now());
        when(courses.findById(course.getId())).thenReturn(Optional.of(course));
        when(sections.countByCourseId(course.getId())).thenReturn(1L);
        when(lessons.countWithMaterialByCourseId(course.getId())).thenReturn(1L);

        CourseResponse published = service.changeVisibility(owner, course.getId(), CourseStatus.PUBLISHED);
        assertEquals(CourseStatus.PUBLISHED, published.status());
        assertNotNull(published.publishedAt());
        assertNull(course.getRejectedAt());
        LocalDateTime firstPublishedAt = published.publishedAt();

        CourseResponse hidden = service.changeVisibility(owner, course.getId(), CourseStatus.HIDDEN);
        assertEquals(CourseStatus.HIDDEN, hidden.status());

        CourseResponse restored = service.changeVisibility(owner, course.getId(), CourseStatus.PUBLISHED);
        assertEquals(CourseStatus.PUBLISHED, restored.status());
        assertEquals(firstPublishedAt, restored.publishedAt());
    }

    @Test
    void invalidVisibilityChangesAreRejected() {
        Course published = course(CourseStatus.PUBLISHED);
        when(courses.findById(published.getId())).thenReturn(Optional.of(published));
        assertCode("INVALID_VISIBILITY_CHANGE",
                () -> service.changeVisibility(owner, published.getId(), CourseStatus.DRAFT));
        assertCode("VALIDATION_ERROR",
                () -> service.changeVisibility(owner, published.getId(), null));

        Course draft = course(CourseStatus.DRAFT);
        when(courses.findById(draft.getId())).thenReturn(Optional.of(draft));
        assertCode("INVALID_VISIBILITY_CHANGE",
                () -> service.changeVisibility(owner, draft.getId(), CourseStatus.HIDDEN));

        assertCode("COURSE_FORBIDDEN",
                () -> service.changeVisibility(otherUser, published.getId(), CourseStatus.HIDDEN));
    }

    @Test
    void sameVisibilityIsANoOp() {
        Course course = course(CourseStatus.PUBLISHED);
        when(courses.findById(course.getId())).thenReturn(Optional.of(course));

        CourseResponse response = service.changeVisibility(owner, course.getId(), CourseStatus.PUBLISHED);

        assertEquals(CourseStatus.PUBLISHED, response.status());
        verify(courses, never()).save(any(Course.class));
    }

    @Test
    void instructorListClampsPageSizeAndMapsRows() {
        Course course = course(CourseStatus.DRAFT);
        when(courses.findAll(org.mockito.ArgumentMatchers.<Specification<Course>>any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(course), PageRequest.of(0, 50), 1));

        PageResponse<InstructorCourseItem> response = service.listCourses(owner, "java", null, -3, 500);

        assertEquals(1, response.content().size());
        assertEquals("Java", response.content().get(0).title());
        assertEquals(50, response.page().size());
        assertEquals(0, response.page().number());
        assertEquals(1, response.page().totalElements());

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(courses).findAll(org.mockito.ArgumentMatchers.<Specification<Course>>any(), pageable.capture());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(50, pageable.getValue().getPageSize());
        assertTrue(pageable.getValue().getSort().isSorted());
    }
}
