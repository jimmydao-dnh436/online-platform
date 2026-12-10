package com.project.online_platform.course.service;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.course.LessonRef;
import com.project.online_platform.course.dto.request.CourseFilter;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.entity.Lesson;
import com.project.online_platform.course.exception.CourseErrors;
import com.project.online_platform.course.repository.CourseRepository;
import com.project.online_platform.course.repository.CourseSpecification;
import com.project.online_platform.course.repository.CourseTeamMemberRepository;
import com.project.online_platform.course.repository.LessonRepository;
import com.project.online_platform.shared.security.rbac.AccessPolicy;
import com.project.online_platform.shared.security.rbac.CourseRoles;
import com.project.online_platform.shared.security.rbac.Permission;

/** Implements the public Course contract used by the Learning and Administration modules. */
@Service
public class CourseApiAdapter implements CourseApi {

    private final CourseRepository courses;
    private final LessonRepository lessons;
    private final CourseTeamMemberRepository teamMembers;

    private final AccessPolicy policy;

    public CourseApiAdapter(CourseRepository courses, LessonRepository lessons,
            CourseTeamMemberRepository teamMembers, AccessPolicy policy) {
        this.courses = courses;
        this.lessons = lessons;
        this.teamMembers = teamMembers;
        this.policy = policy;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CourseRef> findCourse(UUID courseId) {
        return courses.findById(courseId).map(this::toRef);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, CourseRef> findCourses(Collection<UUID> courseIds) {
        if (courseIds == null || courseIds.isEmpty()) {
            return Map.of();
        }
        return courses.findAllById(courseIds).stream()
                .collect(Collectors.toMap(Course::getId, this::toRef));
    }

    @Override
    @Transactional(readOnly = true)
    public List<LessonRef> findOrderedLessons(UUID courseId) {
        return lessons.findForCourse(courseId).stream().map(this::toLessonRef).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, LessonRef> findLessons(Collection<UUID> lessonIds) {
        if (lessonIds == null || lessonIds.isEmpty()) {
            return Map.of();
        }
        return lessons.findAllById(lessonIds).stream()
                .collect(Collectors.toMap(Lesson::getId, this::toLessonRef));
    }

    /**
     * COURSE_ADMIN is the creator ({@code courses.instructor_id}); INSTRUCTOR is a {@code course_team_members} row
     * and carries that row's {@code can_grade} flag. Two cheap lookups at most, both by key.
     */
    @Override
    @Transactional(readOnly = true)
    public CourseRoles courseRolesOf(UUID courseId, UUID userId) {
        if (courseId == null || userId == null) {
            return CourseRoles.NONE;
        }
        if (courses.existsByIdAndInstructorId(courseId, userId)) {
            return CourseRoles.courseAdmin();
        }
        return teamMembers.findByCourseIdAndUserId(courseId, userId)
                .map(member -> CourseRoles.instructor(member.isCanGrade()))
                .orElse(CourseRoles.NONE);
    }

    /** Owner or teaching assistant: any role held in the course. Membership is not a permission. */
    @Override
    @Transactional(readOnly = true)
    public boolean isCourseTeamMember(UUID courseId, UUID userId) {
        return courseRolesOf(courseId, userId).isTeamMember();
    }

    /**
     * Owner only (a teaching assistant does not inherit management powers). Asked as the permission
     * {@code course:update}, which the default matrix gives to COURSE_ADMIN alone (also guarding Interaction's
     * announcements, deadline reminders and moderation until dedicated interaction permissions exist).
     */
    @Override
    @Transactional(readOnly = true)
    public boolean canManageCourse(UUID courseId, UUID userId) {
        return policy.allows(courseRolesOf(courseId, userId), Permission.COURSE_UPDATE);
    }

    /** Owner, or a teaching assistant whose {@code can_grade} flag is on: the permission {@code assessment:grade}. */
    @Override
    @Transactional(readOnly = true)
    public boolean canGrade(UUID courseId, UUID userId) {
        return policy.allows(courseRolesOf(courseId, userId), Permission.ASSESSMENT_GRADE);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CourseRef> searchCourses(String query, String visibility, Pageable pageable) {
        CourseStatus status = parseVisibility(visibility);
        return courses.findAll(CourseSpecification.byFilter(new CourseFilter(query, null, null), status),
                pageable).map(this::toRef);
    }

    @Override
    @Transactional
    public CourseRef changeVisibilityByAdmin(UUID courseId, String newVisibility) {
        Course course = courses.findById(courseId).orElseThrow(() -> CourseErrors.courseNotFound(courseId));
        CourseStatus target = parseVisibility(newVisibility);
        if (target == null) {
            throw CourseErrors.invalidField("visibility", "is required");
        }

        CourseStatus current = course.getStatus();
        if (current == target) {
            return toRef(course);
        }

        boolean allowed = target == CourseStatus.HIDDEN
                ? current == CourseStatus.DRAFT || current == CourseStatus.PUBLISHED
                : target == CourseStatus.PUBLISHED && current == CourseStatus.HIDDEN;
        if (!allowed) {
            throw CourseErrors.invalidVisibility(current.name(), target.name());
        }

        course.setStatus(target);
        if (target == CourseStatus.PUBLISHED && course.getPublishedAt() == null) {
            course.setPublishedAt(Instant.now());
        }
        return toRef(courses.save(course));
    }

    private static CourseStatus parseVisibility(String visibility) {
        if (visibility == null || visibility.isBlank()) {
            return null;
        }
        try {
            return CourseStatus.valueOf(visibility.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw CourseErrors.invalidField("visibility", "must be DRAFT, PUBLISHED or HIDDEN");
        }
    }

    private CourseRef toRef(Course course) {
        return new CourseRef(course.getId(), course.getTitle(), course.getStatus().name(),
                course.getInstructorId(), null, course.getThumbnailUrl());
    }

    private LessonRef toLessonRef(Lesson lesson) {
        return new LessonRef(lesson.getId(), lesson.getSection().getCourse().getId(),
                lesson.getSection().getId(), lesson.getSection().getTitle(),
                lesson.getSection().getPosition(), lesson.getPosition(), lesson.getTitle(),
                lesson.getContentType().name(), lesson.getDurationSeconds());
    }
}
