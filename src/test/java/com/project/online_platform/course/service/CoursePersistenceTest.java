package com.project.online_platform.course.service;
/*
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.dto.request.CreateCourseRequest;
import com.project.online_platform.course.dto.request.CreateLessonRequest;
import com.project.online_platform.course.dto.request.CreateSectionRequest;
import com.project.online_platform.course.dto.request.CourseFilter;
import com.project.online_platform.course.dto.request.CourseSort;
import com.project.online_platform.course.dto.response.CourseDetail;
import com.project.online_platform.course.dto.response.CourseResponse;
import com.project.online_platform.course.dto.response.CourseSummary;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.dto.response.SectionResponse;
import com.project.online_platform.course.entity.Category;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.entity.ContentType;
import com.project.online_platform.course.entity.CourseLevel;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.repository.CategoryRepository;

/** End-to-end persistence check of the Course module against the Flyway schema. */
/*
@SpringBootTest
@Transactional
class CoursePersistenceTest {

    @Autowired
    private CourseService courseService;

    @Autowired
    private CourseContentService contentService;

    @Autowired
    private CatalogService catalogService;

    @Autowired
    private CourseApiAdapter courseApi;

    @Autowired
    private CategoryRepository categories;

    @Test
    void createContentPublishAndReadThroughTheCatalogue() {
        String suffix = UUID.randomUUID().toString();
        Category category = new Category();
        category.setTitle("Persistence " + suffix);
        category.setSlug("persistence-" + suffix);
        category.setStatus(CategoryStatus.PUBLIC);
        category = categories.save(category);

        UUID owner = UUID.randomUUID();
        CourseResponse course = courseService.createCourse(owner, new CreateCourseRequest(
                "Persistence Course " + suffix, "Subtitle " + suffix, "Description", "Requirements", null,
                category.getId(), CourseLevel.INTERMEDIATE));
        assertEquals(CourseStatus.DRAFT, course.status());
        assertEquals("Subtitle " + suffix, course.subtitle());
        assertEquals(CourseLevel.INTERMEDIATE, course.level());

        SectionResponse section = contentService.createSection(owner, course.id(),
                new CreateSectionRequest("Chapter", "Chapter description"));
        SectionResponse.LessonResponse lesson = contentService.createLesson(owner, course.id(), section.id(),
                new CreateLessonRequest("Video lesson", null, ContentType.VIDEO,
                        "https://example.test/video.mp4", null, 60));
        assertNotNull(lesson.id());

        CourseResponse published = courseService.changeVisibility(owner, course.id(), CourseStatus.PUBLISHED);
        assertEquals(CourseStatus.PUBLISHED, published.status());
        assertNotNull(published.publishedAt());

        PageResponse<CourseSummary> found = catalogService.search(
                new CourseFilter("Persistence Course " + suffix, category.getId(), null), CourseSort.NEWEST, 0, 20);
        assertTrue(found.content().stream().anyMatch(item -> item.id().equals(course.id())));

        CourseDetail detail = catalogService.getPublicBySlug(published.slug());
        assertEquals(course.id(), detail.id());
        assertEquals(1, detail.sections().size());
        assertEquals(1, detail.sections().get(0).lessons().size());
        assertEquals(lesson.id(), detail.sections().get(0).lessons().get(0).id());

        assertEquals(1, courseApi.findOrderedLessons(course.id()).size());
        assertEquals("PUBLISHED", courseApi.findCourse(course.id()).orElseThrow().visibility());
    }
}
*/
