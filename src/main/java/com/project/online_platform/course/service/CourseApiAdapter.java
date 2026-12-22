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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.course.LessonMaterial;
import com.project.online_platform.course.LessonRef;
import com.project.online_platform.course.VisibilityChange;
import com.project.online_platform.course.dto.request.CourseFilter;
import com.project.online_platform.course.entity.CategoryStatus;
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
import com.project.online_platform.user.UserApi;

/** Implements the public Course contract used by the Learning and Administration modules. */
@Service
public class CourseApiAdapter implements CourseApi {

    private final CourseRepository courses;
    private final LessonRepository lessons;
    private final CourseTeamMemberRepository teamMembers;

    private final AccessPolicy policy;
    /** Public contract of the User module: owner display names are fetched in one batch, never per course. */
    private final UserApi users;
    /** The owner's publish rule, reused so an administrator restore cannot publish what the owner could not. */
    private final CoursePublishPolicy publishPolicy;

    public CourseApiAdapter(CourseRepository courses, LessonRepository lessons,
            CourseTeamMemberRepository teamMembers, AccessPolicy policy, CoursePublishPolicy publishPolicy,
            UserApi users) {
        this.courses = courses;
        this.lessons = lessons;
        this.teamMembers = teamMembers;
        this.policy = policy;
        this.publishPolicy = publishPolicy;
        this.users = users;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CourseRef> findCourse(UUID courseId) {
        return courses.findById(courseId).map(course -> toRefs(List.of(course)).get(0));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, CourseRef> findCourses(Collection<UUID> courseIds) {
        if (courseIds == null || courseIds.isEmpty()) {
            return Map.of();
        }
        return toRefs(courses.findAllById(courseIds)).stream()
                .collect(Collectors.toMap(CourseRef::id, ref -> ref));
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
     * One lesson by key. The course id is compared with the lesson's own course so a lesson id paired with the wrong
     * course reads as absent, exactly as if it did not exist.
     */
    @Override
    @Transactional(readOnly = true)
    public Optional<LessonMaterial> findLessonMaterial(UUID courseId, UUID lessonId) {
        if (courseId == null || lessonId == null) {
            return Optional.empty();
        }
        return lessons.findById(lessonId)
                .filter(lesson -> courseId.equals(lesson.getSection().getCourse().getId()))
                .map(lesson -> new LessonMaterial(lesson.getId(), courseId, lesson.getContentUrl(),
                        lesson.getContent()));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isInPrivateCategory(UUID courseId) {
        return courses.existsByIdAndCategory_Status(courseId, CategoryStatus.PRIVATE);
    }

    @Override
    @Transactional
    public void lockForEnrolment(UUID courseId) {
        courses.findByIdForShare(courseId);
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
        // A page needs a total order: without ORDER BY the database may return the rows in a different order for each
        // page request, so a course could appear on two pages or on none. Id breaks ties between equal update times.
        Pageable stable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("id")));
        Page<Course> page = courses.findAll(CourseSpecification.byFilter(new CourseFilter(query, null, null), status),
                stable);
        List<CourseRef> refs = toRefs(page.getContent());
        return new PageImpl<>(refs, stable, page.getTotalElements());
    }

    /**
     * FR-ADM-04. The input is validated first, then the course row is locked ({@code SELECT ... FOR UPDATE}) and the
     * decision is made on the locked state: two administrators (or an administrator and the owner) are serialized,
     * and the second one sees the first one's result. Go equivalent: take a per-course mutex, then read the status.
     * <ul>
     *   <li>Same visibility as now: no write, {@code changed == false}. Except hiding a course that its owner hid:
     *       that sets {@code hiddenByAdmin}.</li>
     *   <li>Hide: only from PUBLISHED. A DRAFT is refused (its content would be frozen for good, see
     *       {@code COURSE_CONTENT_LOCKED}) and so is anything else. The hide sets {@code hiddenByAdmin}, the flag the
     *       owner's own visibility change checks.</li>
     *   <li>Restore: only from HIDDEN with {@code hiddenByAdmin} set (never over the owner's own hide), and only when
     *       the course still passes the owner's publish rule. The flag is cleared.</li>
     * </ul>
     * The write goes through {@code saveAndFlush} so {@code version} is incremented: an editor form the owner loaded
     * before the hide is then answered with {@code COURSE_VERSION_CONFLICT} instead of silently overwriting it.
     */
    @Override
    @Transactional
    public VisibilityChange changeVisibilityByAdmin(UUID courseId, String newVisibility) {
        CourseStatus target = parseVisibility(newVisibility);
        if (target == null) {
            throw CourseErrors.invalidField("visibility", "is required");
        }
        // Lock first: everything below is decided on the state no other writer can change until this commit.
        Course course = courses.findByIdForUpdate(courseId).orElseThrow(() -> CourseErrors.courseNotFound(courseId));

        CourseStatus current = course.getStatus();
        // An administrator hiding a course that only its owner hid is a real change: it takes the right to publish it
        // again away from the owner.
        boolean takesOverOwnerHide = target == CourseStatus.HIDDEN && current == CourseStatus.HIDDEN
                && !course.isHiddenByAdmin();
        if (current == target && !takesOverOwnerHide) {
            // Idempotent repeat: nothing is written, so the caller must not audit or announce anything.
            return new VisibilityChange(toRefs(List.of(course)).get(0), false, current.name());
        }

        if (takesOverOwnerHide) {
            course.setHiddenByAdmin(true);
        } else if (target == CourseStatus.HIDDEN) {
            if (current != CourseStatus.PUBLISHED) {
                throw CourseErrors.invalidVisibility(current.name(), target.name());
            }
            course.setStatus(CourseStatus.HIDDEN);
            course.setHiddenByAdmin(true);
        } else if (target == CourseStatus.PUBLISHED) {
            if (current != CourseStatus.HIDDEN) {
                throw CourseErrors.invalidVisibility(current.name(), target.name());
            }
            // Decision Q2: an administrator never overrides a course its owner chose to hide.
            if (!course.isHiddenByAdmin()) {
                throw CourseErrors.notHiddenByAdmin();
            }
            // The same rule as the owner's publish, applied as a guard: a restored course must still be publishable.
            if (!publishPolicy.isPublishable(courseId)) {
                throw CourseErrors.notReadyToPublish();
            }
            course.setStatus(CourseStatus.PUBLISHED);
            course.setHiddenByAdmin(false);
            if (course.getPublishedAt() == null) {
                course.setPublishedAt(Instant.now());
            }
        } else {
            // DRAFT is never a target of an administrator.
            throw CourseErrors.invalidVisibility(current.name(), target.name());
        }

        return new VisibilityChange(toRefs(List.of(flushVersioned(course))).get(0), true, current.name());
    }

    /**
     * Writes now so the incremented {@code version} is already on the entity. The row lock makes an optimistic-lock
     * failure unlikely here; it keeps the same 409 code as the owner's path as a safety net.
     */
    private Course flushVersioned(Course course) {
        try {
            return courses.saveAndFlush(course);
        } catch (ObjectOptimisticLockingFailureException ex) {
            throw CourseErrors.versionConflict();
        }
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

    /**
     * Maps courses to the public view and fills {@code ownerName} with one batched lookup for all owners of the
     * list. A missing name (deleted owner) stays null: the id is the contract, the name is a convenience.
     */
    private List<CourseRef> toRefs(Collection<Course> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> names = users.displayNames(list.stream().map(Course::getInstructorId).distinct().toList());
        return list.stream().map(course -> new CourseRef(course.getId(), course.getTitle(),
                course.getStatus().name(), course.getInstructorId(), names.get(course.getInstructorId()),
                course.getThumbnailUrl(), course.isHiddenByAdmin())).toList();
    }

    private LessonRef toLessonRef(Lesson lesson) {
        return new LessonRef(lesson.getId(), lesson.getSection().getCourse().getId(),
                lesson.getSection().getId(), lesson.getSection().getTitle(),
                lesson.getSection().getPosition(), lesson.getPosition(), lesson.getTitle(),
                lesson.getContentType().name(), lesson.getDurationSeconds());
    }
}
