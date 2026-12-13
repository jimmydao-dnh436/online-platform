package com.project.online_platform.course.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
import com.project.online_platform.course.exception.CourseErrors;
import com.project.online_platform.course.mapper.CourseMapper;
import com.project.online_platform.course.repository.LessonRepository;
import com.project.online_platform.course.repository.SectionRepository;
import com.project.online_platform.shared.security.rbac.Permission;
import com.project.online_platform.shared.web.HttpUrls;

/** UC-CRS-04 Organise chapters and lessons, UC-CRS-05 Manage lesson materials. */
@Service
public class CourseContentService {

    private static final int REORDER_OFFSET = 1_000_000;

    private final CourseAccess courseAccess;
    private final SectionRepository sections;
    private final LessonRepository lessons;

    public CourseContentService(CourseAccess courseAccess, SectionRepository sections, LessonRepository lessons) {
        this.courseAccess = courseAccess;
        this.sections = sections;
        this.lessons = lessons;
    }

    @Transactional(readOnly = true)
    public List<SectionResponse> listSections(UUID userId, UUID courseId) {
        // Reading the outline is part of editing the content, so it asks for the same permission; no lock is needed.
        courseAccess.requirePermission(courseId, userId, Permission.COURSE_CONTENT_UPDATE);
        return toSectionResponses(courseId);
    }

    @Transactional
    public SectionResponse createSection(UUID userId, UUID courseId, CreateSectionRequest request) {
        Course course = lockDraftCourse(userId, courseId);

        Section section = new Section();
        section.setCourse(course);
        section.setTitle(request.title().trim());
        section.setDescription(normalizeNullable(request.description()));
        section.setPosition(sections.findMaxPosition(courseId) + 1);

        return CourseMapper.toSectionResponse(sections.save(section), List.of());
    }

    @Transactional
    public SectionResponse updateSection(UUID userId, UUID courseId, UUID sectionId, UpdateSectionRequest request) {
        lockDraftCourse(userId, courseId);
        Section section = requireSection(courseId, sectionId);

        if (request.title() != null) {
            String title = request.title().trim();
            if (title.isBlank()) {
                throw CourseErrors.invalidField("title", "Title is required");
            }
            section.setTitle(title);
        }
        if (request.description() != null) {
            section.setDescription(normalizeNullable(request.description()));
        }

        return CourseMapper.toSectionResponse(sections.save(section),
                lessons.findBySectionIdOrderByPositionAsc(sectionId));
    }

    @Transactional
    public void deleteSection(UUID userId, UUID courseId, UUID sectionId) {
        lockDraftCourse(userId, courseId);
        Section section = requireSection(courseId, sectionId);
        if (lessons.countBySectionId(sectionId) > 0) {
            throw CourseErrors.sectionNotEmpty();
        }
        sections.delete(section);
    }

    /** FR-CRS-07: rewrite every position in one transaction; the offset avoids unique-key clashes. */
    @Transactional
    public List<SectionResponse> reorderSections(UUID userId, UUID courseId, ReorderRequest request) {
        lockDraftCourse(userId, courseId);
        List<Section> current = sections.findByCourseIdOrderByPositionAsc(courseId);
        requireExactOrder(current.stream().map(Section::getId).toList(), request.ids(), "ids");
        Map<UUID, Section> byId = current.stream()
                .collect(Collectors.toMap(Section::getId, section -> section));

        for (Section section : current) {
            section.setPosition(section.getPosition() + REORDER_OFFSET);
        }
        sections.flush();

        for (int i = 0; i < request.ids().size(); i++) {
            byId.get(request.ids().get(i)).setPosition(i + 1);
        }
        sections.flush();

        return toSectionResponses(courseId);
    }

    @Transactional
    public SectionResponse.LessonResponse createLesson(UUID userId, UUID courseId, UUID sectionId,
            CreateLessonRequest request) {
        lockDraftCourse(userId, courseId);
        Section section = requireSection(courseId, sectionId);

        Lesson lesson = new Lesson();
        lesson.setSection(section);
        lesson.setTitle(request.title().trim());
        lesson.setDescription(normalizeNullable(request.description()));
        lesson.setContentType(request.contentType());
        lesson.setContentUrl(normalizeNullable(request.contentUrl()));
        lesson.setContent(normalizeContent(request.content()));
        lesson.setDurationSeconds(request.durationSeconds());
        lesson.setPosition(lessons.findMaxPosition(sectionId) + 1);
        validateMaterial(request.contentType(), lesson.getContentUrl(), lesson.getContent(),
                lesson.getDurationSeconds());

        return CourseMapper.toLessonResponse(lessons.save(lesson));
    }

    @Transactional
    public SectionResponse.LessonResponse updateLesson(UUID userId, UUID courseId, UUID sectionId, UUID lessonId,
            UpdateLessonRequest request) {
        lockDraftCourse(userId, courseId);
        requireSection(courseId, sectionId);
        Lesson lesson = requireLesson(sectionId, lessonId);

        // Merge the request into the stored values first and change the entity only after the final state is
        // valid, so a rejected patch leaves nothing half-applied on the managed entity.
        String title = lesson.getTitle();
        if (request.title() != null) {
            title = request.title().trim();
            if (title.isBlank()) {
                throw CourseErrors.invalidField("title", "Title is required");
            }
        }
        String description = request.description() == null ? lesson.getDescription()
                : normalizeNullable(request.description());
        // null/missing keeps the stored value; a blank string clears it. contentType is never patched.
        String url = request.contentUrl() == null ? lesson.getContentUrl()
                : normalizeNullable(request.contentUrl());
        String body = request.content() == null ? lesson.getContent() : normalizeContent(request.content());
        Integer duration = request.durationSeconds() == null ? lesson.getDurationSeconds()
                : request.durationSeconds();

        // Validate the final state as a whole, so a patch can never leave a VIDEO without a URL or duration.
        validateMaterial(lesson.getContentType(), url, body, duration);

        lesson.setTitle(title);
        lesson.setDescription(description);
        lesson.setContentUrl(url);
        lesson.setContent(body);
        lesson.setDurationSeconds(duration);

        return CourseMapper.toLessonResponse(lessons.save(lesson));
    }

    @Transactional
    public void deleteLesson(UUID userId, UUID courseId, UUID sectionId, UUID lessonId) {
        lockDraftCourse(userId, courseId);
        requireSection(courseId, sectionId);
        lessons.delete(requireLesson(sectionId, lessonId));
    }

    @Transactional
    public List<SectionResponse.LessonResponse> reorderLessons(UUID userId, UUID courseId, UUID sectionId,
            ReorderRequest request) {
        lockDraftCourse(userId, courseId);
        requireSection(courseId, sectionId);

        List<Lesson> current = lessons.findBySectionIdOrderByPositionAsc(sectionId);
        requireExactOrder(current.stream().map(Lesson::getId).toList(), request.ids(), "ids");
        Map<UUID, Lesson> byId = current.stream()
                .collect(Collectors.toMap(Lesson::getId, lesson -> lesson));

        for (Lesson lesson : current) {
            lesson.setPosition(lesson.getPosition() + REORDER_OFFSET);
        }
        lessons.flush();

        for (int i = 0; i < request.ids().size(); i++) {
            byId.get(request.ids().get(i)).setPosition(i + 1);
        }
        lessons.flush();

        return request.ids().stream().map(byId::get).map(CourseMapper::toLessonResponse).toList();
    }

    /**
     * Entry point of every write in this class. It takes the course row lock first (lock order: Course, then
     * Section, then Lesson), so a concurrent publish, team change or other content write waits for this
     * transaction, and only then refuses once the course has left DRAFT. Checking the status after the lock is
     * what keeps "publish" and "add a lesson" strictly one after the other.
     */
    private Course lockDraftCourse(UUID userId, UUID courseId) {
        Course course = courseAccess.requirePermissionForUpdate(courseId, userId, Permission.COURSE_CONTENT_UPDATE);
        requireDraft(course);
        return course;
    }

    /** PUBLISHED and HIDDEN courses may already have learners with progress, so their structure is frozen. */
    private static void requireDraft(Course course) {
        if (course.getStatus() != CourseStatus.DRAFT) {
            throw CourseErrors.contentLocked();
        }
    }

    private List<SectionResponse> toSectionResponses(UUID courseId) {
        List<Section> courseSections = sections.findByCourseIdOrderByPositionAsc(courseId);
        Map<UUID, List<Lesson>> lessonsBySection = new LinkedHashMap<>();
        for (Lesson lesson : lessons.findForCourse(courseId)) {
            lessonsBySection.computeIfAbsent(lesson.getSection().getId(), ignored -> new ArrayList<>()).add(lesson);
        }
        return courseSections.stream()
                .map(section -> CourseMapper.toSectionResponse(section,
                        lessonsBySection.getOrDefault(section.getId(), List.of())))
                .toList();
    }

    private Section requireSection(UUID courseId, UUID sectionId) {
        return sections.findByIdAndCourseId(sectionId, courseId)
                .orElseThrow(() -> CourseErrors.sectionNotFound(sectionId));
    }

    private Lesson requireLesson(UUID sectionId, UUID lessonId) {
        return lessons.findByIdAndSectionId(lessonId, sectionId)
                .orElseThrow(() -> CourseErrors.lessonNotFound(lessonId));
    }

    private static void requireExactOrder(List<UUID> existingIds, List<UUID> requestedIds, String field) {
        if (requestedIds == null || requestedIds.stream().anyMatch(id -> id == null)
                || requestedIds.size() != existingIds.size()
                || new HashSet<>(requestedIds).size() != requestedIds.size()
                || !new HashSet<>(requestedIds).equals(new HashSet<>(existingIds))) {
            throw CourseErrors.invalidField(field, "must contain every id exactly once");
        }
    }

    private static void validateMaterial(ContentType type, String contentUrl, String content, Integer duration) {
        if (type == null) {
            throw CourseErrors.invalidField("contentType", "is required");
        }
        // A stored URL is always checked, whatever the type, so a bad link can never be saved.
        if (contentUrl != null && !HttpUrls.isHttpUrl(contentUrl)) {
            throw CourseErrors.invalidField("contentUrl", "must be an absolute http or https URL");
        }
        switch (type) {
            case VIDEO -> {
                if (contentUrl == null) {
                    throw CourseErrors.invalidField("contentUrl", "is required for a video lesson");
                }
                if (duration == null || duration < 1) {
                    throw CourseErrors.invalidField("durationSeconds", "must be positive for a video lesson");
                }
            }
            case TEXT -> {
                if (content == null) {
                    throw CourseErrors.invalidField("content", "is required for a text lesson");
                }
            }
            case DOCUMENT, SLIDES -> {
                if (contentUrl == null) {
                    throw CourseErrors.invalidField("contentUrl", "is required for this lesson type");
                }
            }
        }
    }

    private static String normalizeNullable(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String normalizeContent(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
