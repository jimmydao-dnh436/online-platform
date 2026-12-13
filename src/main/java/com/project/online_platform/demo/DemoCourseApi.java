package com.project.online_platform.demo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.course.LessonMaterial;
import com.project.online_platform.course.LessonRef;
import com.project.online_platform.course.VisibilityChange;
import com.project.online_platform.shared.error.ApiException;

/** In-memory stand-in for the Course module, which does not implement CourseApi yet. Demo profile only. */
@Component
@Primary
@Profile("demo")
class DemoCourseApi implements CourseApi {

    private final Map<UUID, CourseRef> courses = new LinkedHashMap<>();
    private final Map<UUID, LessonRef> lessons = new LinkedHashMap<>();

    DemoCourseApi() {
        add(DemoData.COURSE_DB, "Introduction to Databases", "PUBLISHED");
        add(DemoData.COURSE_WEB, "Web Basics", "PUBLISHED");
        add(DemoData.COURSE_DRAFT, "Draft: Algorithms", "DRAFT");
        lesson(1, DemoData.COURSE_DB, 1, "Relational model", 1, "What is a database", "VIDEO", 600);
        lesson(2, DemoData.COURSE_DB, 1, "Relational model", 2, "Reading: relations", "DOCUMENT", null);
        lesson(3, DemoData.COURSE_DB, 2, "SQL", 1, "SELECT basics", "VIDEO", 900);
        lesson(4, DemoData.COURSE_DB, 2, "SQL", 2, "Exercises", "TEXT", null);
        lesson(5, DemoData.COURSE_WEB, 1, "HTML", 1, "Your first page", "VIDEO", 300);
        lesson(6, DemoData.COURSE_WEB, 1, "HTML", 2, "Summary", "TEXT", null);
    }

    private void add(UUID id, String title, String visibility) {
        courses.put(id, new CourseRef(id, title, visibility, DemoData.INSTRUCTOR, "Dr. Lan", null));
    }

    private void lesson(long n, UUID courseId, long chapter, String chapterTitle, int position, String title,
            String type, Integer seconds) {
        UUID id = new UUID(1, n);
        lessons.put(id, new LessonRef(id, courseId, new UUID(2, chapter * 10 + courseId.getLeastSignificantBits()),
                chapterTitle, (int) chapter, position, title, type, seconds));
    }

    @Override
    public synchronized Optional<CourseRef> findCourse(UUID courseId) {
        return Optional.ofNullable(courses.get(courseId));
    }

    @Override
    public synchronized Map<UUID, CourseRef> findCourses(Collection<UUID> courseIds) {
        return courseIds.stream().filter(courses::containsKey)
                .collect(Collectors.toMap(Function.identity(), courses::get, (a, b) -> a, LinkedHashMap::new));
    }

    @Override
    public List<LessonRef> findOrderedLessons(UUID courseId) {
        return lessons.values().stream().filter(l -> l.courseId().equals(courseId))
                .sorted(Comparator.comparingInt(LessonRef::chapterPosition).thenComparingInt(LessonRef::lessonPosition))
                .toList();
    }

    @Override
    public Map<UUID, LessonRef> findLessons(Collection<UUID> lessonIds) {
        return lessonIds.stream().filter(lessons::containsKey)
                .collect(Collectors.toMap(Function.identity(), lessons::get, (a, b) -> a, LinkedHashMap::new));
    }

    /** The demo lessons carry no material; the player shows its "no material yet" message for them. */
    @Override
    public Optional<LessonMaterial> findLessonMaterial(UUID courseId, UUID lessonId) {
        LessonRef lesson = lessons.get(lessonId);
        if (lesson == null || !lesson.courseId().equals(courseId)) {
            return Optional.empty();
        }
        return Optional.of(new LessonMaterial(lessonId, courseId, null, null));
    }

    @Override
    public boolean isCourseTeamMember(UUID courseId, UUID userId) {
        return DemoData.INSTRUCTOR.equals(userId);
    }

    @Override
    public synchronized Page<CourseRef> searchCourses(String query, String visibility, Pageable pageable) {
        List<CourseRef> found = new ArrayList<>();
        for (CourseRef c : courses.values()) {
            boolean titleOk = query == null || c.title().toLowerCase().contains(query.toLowerCase());
            if (titleOk && (visibility == null || visibility.equals(c.visibility()))) {
                found.add(c);
            }
        }
        return DemoPages.of(found, pageable);
    }

    @Override
    public synchronized VisibilityChange changeVisibilityByAdmin(UUID courseId, String newVisibility) {
        CourseRef old = courses.get(courseId);
        if (old == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "COURSE_NOT_FOUND", "Course not found");
        }
        CourseRef updated = new CourseRef(old.id(), old.title(), newVisibility, old.ownerId(), old.ownerName(),
                old.thumbnailUrl());
        courses.put(courseId, updated);
        // The demo store applies any value; it only reports whether the visibility really differed.
        return new VisibilityChange(updated, !old.visibility().equals(newVisibility));
    }


    /*
    canManageCourse and canGrade are not really implemented in this demo version, it automatically returns true.
    */
    @Override 
    public boolean canManageCourse(UUID courseId, UUID userId) {
        return true;
    }

    @Override 
    public boolean canGrade(UUID courseId, UUID userId) {
        return true; 
    }
}
