package com.project.online_platform.course.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import com.project.online_platform.course.dto.request.CourseFilter;
import com.project.online_platform.course.dto.request.CourseSort;
import com.project.online_platform.course.dto.response.CourseDetail;
import com.project.online_platform.course.dto.response.CourseSummary;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.entity.CategoryEntity;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.entity.ContentType;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseLevel;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.entity.Lesson;
import com.project.online_platform.course.entity.Section;
import com.project.online_platform.course.repository.CourseRepository;
import com.project.online_platform.course.repository.LessonRepository;
import com.project.online_platform.course.repository.SectionRepository;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.user.UserApi;

/** UC-CRS-01 Browse and search catalogue, UC-CRS-02 View course detail. */
class CatalogServiceTest {

    private final CourseRepository courses = mock(CourseRepository.class);
    private final SectionRepository sections = mock(SectionRepository.class);
    private final LessonRepository lessons = mock(LessonRepository.class);
    private final UserApi users = mock(UserApi.class);
    private final CatalogService service = new CatalogService(courses, sections, lessons, users);

    private static CategoryEntity category() {
        CategoryEntity category = new CategoryEntity();
        category.setId(UUID.randomUUID());
        category.setTitle("Programming");
        category.setSlug("programming");
        category.setStatus(CategoryStatus.PUBLIC);
        return category;
    }

    private static Course course(CourseStatus status) {
        Course course = new Course();
        course.setId(UUID.randomUUID());
        course.setTitle("Java");
        course.setSlug("java");
        course.setDescription("Description");
        course.setRequirements("Requirements");
        course.setCategory(category());
        course.setInstructorId(UUID.randomUUID());
        course.setStatus(status);
        course.setLevel(CourseLevel.BEGINNER);
        return course;
    }

    private static Section section(Course course, int position) {
        Section section = new Section();
        section.setId(UUID.randomUUID());
        section.setCourse(course);
        section.setTitle("Chapter");
        section.setDescription("Chapter description");
        section.setPosition(position);
        return section;
    }

    private static Lesson lesson(Section section, int position) {
        Lesson lesson = new Lesson();
        lesson.setId(UUID.randomUUID());
        lesson.setSection(section);
        lesson.setTitle("Lesson " + position);
        lesson.setDescription("Lesson description");
        lesson.setContentType(ContentType.VIDEO);
        lesson.setContentUrl("https://video");
        lesson.setDurationSeconds(60);
        lesson.setPosition(position);
        return lesson;
    }

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    @Test
    void searchClampsPagingAndMapsThePage() {
        Course course = course(CourseStatus.PUBLISHED);
        when(courses.findAll(org.mockito.ArgumentMatchers.<Specification<Course>>any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(course), PageRequest.of(0, 50), 1));

        PageResponse<CourseSummary> response = service.search(
                new CourseFilter("java", course.getCategory().getId(), CourseLevel.BEGINNER),
                CourseSort.NEWEST, -2, 500);

        assertEquals(1, response.content().size());
        assertEquals("Java", response.content().get(0).title());
        assertEquals("Programming", response.content().get(0).categoryName());
        assertEquals(CourseLevel.BEGINNER, response.content().get(0).level());
        assertEquals(50, response.page().size());
        assertEquals(0, response.page().number());

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(courses).findAll(org.mockito.ArgumentMatchers.<Specification<Course>>any(), pageable.capture());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(50, pageable.getValue().getPageSize());
        Sort.Order publishedAt = pageable.getValue().getSort().getOrderFor("publishedAt");
        assertEquals(Sort.Direction.DESC, publishedAt.getDirection());
        assertTrue(pageable.getValue().getSort().isSorted());
    }

    @Test
    void publicDetailContainsTheCurriculumButNoMaterialUrls() {
        Course course = course(CourseStatus.PUBLISHED);
        Section section = section(course, 1);
        Lesson first = lesson(section, 1);
        Lesson second = lesson(section, 2);
        when(courses.findBySlugAndStatus("java", CourseStatus.PUBLISHED)).thenReturn(Optional.of(course));
        when(sections.findByCourseIdOrderByPositionAsc(course.getId())).thenReturn(List.of(section));
        when(lessons.findForCourse(course.getId())).thenReturn(List.of(first, second));
        when(users.displayNames(List.of(course.getInstructorId())))
                .thenReturn(Map.of(course.getInstructorId(), "Taylor Nguyen"));

        CourseDetail detail = service.getPublicBySlug("java");

        assertEquals("Java", detail.title());
        assertEquals("programming", detail.categorySlug());
        assertEquals("Taylor Nguyen", detail.instructorName());
        assertEquals(1, detail.sections().size());
        assertEquals(2, detail.sections().get(0).lessons().size());
        assertEquals(first.getId(), detail.sections().get(0).lessons().get(0).id());
        assertEquals("Lesson 1", detail.sections().get(0).lessons().get(0).title());
        assertEquals(ContentType.VIDEO, detail.sections().get(0).lessons().get(0).contentType());
    }

    @Test
    void publicDetailOfADeletedInstructorHasNoName() {
        Course course = course(CourseStatus.PUBLISHED);
        when(courses.findBySlugAndStatus("java", CourseStatus.PUBLISHED)).thenReturn(Optional.of(course));
        when(users.displayNames(List.of(course.getInstructorId()))).thenReturn(Map.of());

        assertNull(service.getPublicBySlug("java").instructorName());
    }

    @Test
    void unpublishedOrUnknownSlugIsNotFound() {
        when(courses.findBySlugAndStatus("missing", CourseStatus.PUBLISHED)).thenReturn(Optional.empty());

        assertCode("COURSE_NOT_FOUND", () -> service.getPublicBySlug("missing"));
    }
}
