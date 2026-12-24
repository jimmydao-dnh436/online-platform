package com.project.online_platform.course.mapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.project.online_platform.course.dto.request.CreateCourseRequest;
import com.project.online_platform.course.dto.response.CourseDetail;
import com.project.online_platform.course.dto.response.CourseResponse;
import com.project.online_platform.course.dto.response.CourseSummary;
import com.project.online_platform.course.dto.response.InstructorCourseItem;
import com.project.online_platform.course.dto.response.SectionResponse;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.Lesson;
import com.project.online_platform.course.entity.Section;

@Component
public class CourseMapper {

    public Course toEntity(CreateCourseRequest request) {
        Course course = new Course();
        course.setTitle(request.title().trim());
        course.setSubtitle(request.subtitle());
        course.setDescription(request.description());
        course.setRequirements(request.requirements());
        // Trimmed like on update, so a blank value never becomes a thumbnail that is a run of spaces.
        course.setThumbnailUrl(request.thumbnailUrl() == null || request.thumbnailUrl().isBlank()
                ? null : request.thumbnailUrl().trim());
        course.setLevel(request.level());
        return course;
    }

    public CourseResponse toResponse(Course course) {
        return new CourseResponse(
                course.getId(),
                course.getTitle(),
                course.getSubtitle(),
                course.getSlug(),
                course.getDescription(),
                course.getRequirements(),
                course.getThumbnailUrl(),
                course.getLevel(),
                course.getStatus(),
                course.getCategory().getId(),
                course.getCategory().getTitle(),
                course.getInstructorId(),
                course.getCreatedAt(),
                course.getUpdatedAt(),
                course.getPublishedAt(),
                course.getVersion(),
                course.isHiddenByAdmin()
        );
    }

    public static CourseSummary toSummary(Course course) {
        return new CourseSummary(course.getId(), course.getSlug(), course.getTitle(), course.getThumbnailUrl(),
                course.getCategory().getTitle(), course.getLevel());
    }

    public static InstructorCourseItem toInstructorItem(Course course) {
        return new InstructorCourseItem(course.getId(), course.getTitle(), course.getSlug(),
                course.getThumbnailUrl(), course.getLevel(), course.getStatus(), course.getCategory().getTitle(),
                course.getCreatedAt(), course.getUpdatedAt(), course.getPublishedAt());
    }

    public static CourseDetail toDetail(Course course, List<Section> sections, List<Lesson> lessons,
            String instructorName) {
        Map<UUID, List<Lesson>> lessonsBySection = lessons.stream()
                .collect(Collectors.groupingBy(lesson -> lesson.getSection().getId(),
                        LinkedHashMap::new, Collectors.toList()));

        List<CourseDetail.PublicSection> publicSections = sections.stream()
                .map(section -> new CourseDetail.PublicSection(section.getId(), section.getTitle(),
                        section.getDescription(), section.getPosition(),
                        lessonsBySection.getOrDefault(section.getId(), List.of()).stream()
                                .map(CourseMapper::toPublicLesson)
                                .toList()))
                .toList();

        return new CourseDetail(course.getId(), course.getSlug(), course.getTitle(), course.getSubtitle(), course.getThumbnailUrl(),
                course.getDescription(), course.getRequirements(), course.getCategory().getSlug(),
                course.getCategory().getTitle(), course.getLevel(), course.getStatus(), course.getInstructorId(),
                instructorName, course.getPublishedAt(), course.getUpdatedAt(), publicSections);
    }

    public static SectionResponse toSectionResponse(Section section, List<Lesson> lessons) {
        return new SectionResponse(section.getId(), section.getTitle(), section.getDescription(),
                section.getPosition(), lessons.stream().map(CourseMapper::toLessonResponse).toList());
    }

    public static SectionResponse.LessonResponse toLessonResponse(Lesson lesson) {
        return new SectionResponse.LessonResponse(lesson.getId(), lesson.getTitle(), lesson.getDescription(),
                lesson.getContentType(), lesson.getContentUrl(), lesson.getContent(), lesson.getDurationSeconds(),
                lesson.getPosition());
    }

    private static CourseDetail.PublicLesson toPublicLesson(Lesson lesson) {
        return new CourseDetail.PublicLesson(lesson.getId(), lesson.getTitle(), lesson.getDescription(),
                lesson.getContentType(), lesson.getDurationSeconds(), lesson.getPosition());
    }
}
