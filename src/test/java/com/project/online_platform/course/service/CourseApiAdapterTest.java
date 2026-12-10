package com.project.online_platform.course.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import com.project.online_platform.course.CourseRef;
import com.project.online_platform.course.LessonRef;
import com.project.online_platform.course.entity.ContentType;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.entity.Lesson;
import com.project.online_platform.course.entity.Section;
import com.project.online_platform.course.repository.CourseRepository;
import com.project.online_platform.course.repository.CourseTeamMemberRepository;
import com.project.online_platform.course.repository.LessonRepository;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.shared.security.rbac.AccessPolicy;
import com.project.online_platform.shared.security.rbac.CourseRoles;
import com.project.online_platform.shared.security.rbac.RbacTables;
import com.project.online_platform.shared.security.rbac.RbacTestPolicies;
import com.project.online_platform.course.entity.CourseTeamMember;
import com.project.online_platform.shared.security.rbac.RolePermissionRegistry;

/** The Course contract consumed by the Learning and Administration modules. */
class CourseApiAdapterTest {

    private final CourseRepository courses = mock(CourseRepository.class);
    private final LessonRepository lessons = mock(LessonRepository.class);
    private final CourseTeamMemberRepository teamMembers = mock(CourseTeamMemberRepository.class);
    private final CourseApiAdapter adapter = new CourseApiAdapter(courses, lessons, teamMembers,
            RbacTestPolicies.seededPolicy());

    private final UUID owner = UUID.randomUUID();

    private static Course course(CourseStatus status) {
        Course course = new Course();
        course.setId(UUID.randomUUID());
        course.setTitle("Java");
        course.setSlug("java");
        course.setInstructorId(UUID.randomUUID());
        course.setStatus(status);
        course.setThumbnailUrl("https://thumb");
        return course;
    }

    private static Section section(Course course) {
        Section section = new Section();
        section.setId(UUID.randomUUID());
        section.setCourse(course);
        section.setTitle("Chapter");
        section.setPosition(2);
        return section;
    }

    private static Lesson lesson(Section section) {
        Lesson lesson = new Lesson();
        lesson.setId(UUID.randomUUID());
        lesson.setSection(section);
        lesson.setTitle("Lesson");
        lesson.setContentType(ContentType.VIDEO);
        lesson.setDurationSeconds(90);
        lesson.setPosition(3);
        return lesson;
    }

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    @Test
    void findCourseMapsTheHeader() {
        Course course = course(CourseStatus.PUBLISHED);
        course.setInstructorId(owner);
        when(courses.findById(course.getId())).thenReturn(Optional.of(course));

        CourseRef ref = adapter.findCourse(course.getId()).orElseThrow();

        assertEquals(course.getId(), ref.id());
        assertEquals("Java", ref.title());
        assertEquals("PUBLISHED", ref.visibility());
        assertEquals(owner, ref.ownerId());
        assertEquals("https://thumb", ref.thumbnailUrl());
        assertTrue(ref.isPublished());
    }

    @Test
    void findCoursesIsABatchLookup() {
        Course course = course(CourseStatus.PUBLISHED);
        when(courses.findAllById(List.of(course.getId()))).thenReturn(List.of(course));

        Map<UUID, CourseRef> result = adapter.findCourses(List.of(course.getId()));

        assertEquals(1, result.size());
        assertEquals("Java", result.get(course.getId()).title());
        assertTrue(adapter.findCourses(List.of()).isEmpty());
        assertTrue(adapter.findCourses(null).isEmpty());
    }

    @Test
    void findOrderedLessonsIncludesChapterAndLessonOrder() {
        Course course = course(CourseStatus.PUBLISHED);
        Section section = section(course);
        Lesson lesson = lesson(section);
        when(lessons.findForCourse(course.getId())).thenReturn(List.of(lesson));

        List<LessonRef> result = adapter.findOrderedLessons(course.getId());

        assertEquals(1, result.size());
        LessonRef ref = result.get(0);
        assertEquals(lesson.getId(), ref.lessonId());
        assertEquals(course.getId(), ref.courseId());
        assertEquals(section.getId(), ref.chapterId());
        assertEquals("Chapter", ref.chapterTitle());
        assertEquals(2, ref.chapterPosition());
        assertEquals(3, ref.lessonPosition());
        assertEquals("Lesson", ref.title());
        assertEquals("VIDEO", ref.type());
        assertEquals(90, ref.durationSeconds());
        assertTrue(ref.isVideo());
        assertFalse(ref.isDocument());
    }

    @Test
    void findLessonsIsABatchLookup() {
        Course course = course(CourseStatus.PUBLISHED);
        Lesson lesson = lesson(section(course));
        when(lessons.findAllById(List.of(lesson.getId()))).thenReturn(List.of(lesson));

        Map<UUID, LessonRef> result = adapter.findLessons(List.of(lesson.getId()));

        assertEquals(1, result.size());
        assertEquals("Lesson", result.get(lesson.getId()).title());
        assertTrue(adapter.findLessons(List.of()).isEmpty());
        assertTrue(adapter.findLessons(null).isEmpty());
    }

    @Test
    void teamMembershipIncludesTheOwnerAndTeachingAssistants() {
        UUID courseId = UUID.randomUUID();
        UUID assistant = UUID.randomUUID();
        UUID outsider = UUID.randomUUID();
        when(courses.existsByIdAndInstructorId(courseId, owner)).thenReturn(true);
        when(courses.existsByIdAndInstructorId(courseId, assistant)).thenReturn(false);
        when(teamMembers.findByCourseIdAndUserId(courseId, assistant))
                .thenReturn(Optional.of(new CourseTeamMember(courseId, assistant, false, owner)));

        assertTrue(adapter.isCourseTeamMember(courseId, owner));
        assertTrue(adapter.isCourseTeamMember(courseId, assistant));
        assertFalse(adapter.isCourseTeamMember(courseId, outsider));
    }

    @Test
    void canManageCourseIsOwnerOnly() {
        UUID courseId = UUID.randomUUID();
        UUID assistant = UUID.randomUUID();
        when(courses.existsByIdAndInstructorId(courseId, owner)).thenReturn(true);
        when(courses.existsByIdAndInstructorId(courseId, assistant)).thenReturn(false);

        assertTrue(adapter.canManageCourse(courseId, owner));
        assertFalse(adapter.canManageCourse(courseId, assistant));
    }

    @Test
    void canGradeRequiresTheOwnerOrAnEnabledAssistant() {
        UUID courseId = UUID.randomUUID();
        UUID enabled = UUID.randomUUID();
        UUID disabled = UUID.randomUUID();
        when(courses.existsByIdAndInstructorId(courseId, owner)).thenReturn(true);
        when(courses.existsByIdAndInstructorId(courseId, enabled)).thenReturn(false);
        when(courses.existsByIdAndInstructorId(courseId, disabled)).thenReturn(false);
        when(teamMembers.findByCourseIdAndUserId(courseId, enabled))
                .thenReturn(Optional.of(new CourseTeamMember(courseId, enabled, true, owner)));
        when(teamMembers.findByCourseIdAndUserId(courseId, disabled))
                .thenReturn(Optional.of(new CourseTeamMember(courseId, disabled, false, owner)));

        assertTrue(adapter.canGrade(courseId, owner));
        assertTrue(adapter.canGrade(courseId, enabled));
        assertFalse(adapter.canGrade(courseId, disabled));
    }

    @Test
    void courseRolesOfDistinguishesTheCreatorAnAssistantAndAnOutsider() {
        UUID courseId = UUID.randomUUID();
        UUID grader = UUID.randomUUID();
        UUID assistant = UUID.randomUUID();
        UUID outsider = UUID.randomUUID();
        when(courses.existsByIdAndInstructorId(courseId, owner)).thenReturn(true);
        when(teamMembers.findByCourseIdAndUserId(courseId, grader))
                .thenReturn(Optional.of(new CourseTeamMember(courseId, grader, true, owner)));
        when(teamMembers.findByCourseIdAndUserId(courseId, assistant))
                .thenReturn(Optional.of(new CourseTeamMember(courseId, assistant, false, owner)));

        assertEquals(CourseRoles.courseAdmin(), adapter.courseRolesOf(courseId, owner));
        assertEquals(CourseRoles.instructor(true), adapter.courseRolesOf(courseId, grader));
        assertEquals(CourseRoles.instructor(false), adapter.courseRolesOf(courseId, assistant));
        assertEquals(CourseRoles.NONE, adapter.courseRolesOf(courseId, outsider));
    }

    @Test
    void adminSearchAcceptsAnOptionalVisibility() {
        Course course = course(CourseStatus.PUBLISHED);
        when(courses.findAll(org.mockito.ArgumentMatchers.<Specification<Course>>any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(course)));

        Page<CourseRef> result = adapter.searchCourses("java", "published", PageRequest.of(0, 10));

        assertEquals(1, result.getTotalElements());
        assertEquals("PUBLISHED", result.getContent().get(0).visibility());
        assertCode("VALIDATION_ERROR",
                () -> adapter.searchCourses(null, "SECRET", PageRequest.of(0, 10)));
    }

    @Test
    void adminCanHideAPublishedCourse() {
        Course course = course(CourseStatus.PUBLISHED);
        when(courses.findById(course.getId())).thenReturn(Optional.of(course));
        when(courses.save(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));

        CourseRef ref = adapter.changeVisibilityByAdmin(course.getId(), "HIDDEN");

        assertEquals("HIDDEN", ref.visibility());
        assertEquals(CourseStatus.HIDDEN, course.getStatus());
    }

    @Test
    void adminCanHideADraftAndRestoreAHiddenCourse() {
        Course draft = course(CourseStatus.DRAFT);
        when(courses.findById(draft.getId())).thenReturn(Optional.of(draft));
        when(courses.save(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));
        assertEquals("HIDDEN", adapter.changeVisibilityByAdmin(draft.getId(), "hidden").visibility());

        Course hidden = course(CourseStatus.HIDDEN);
        when(courses.findById(hidden.getId())).thenReturn(Optional.of(hidden));
        CourseRef restored = adapter.changeVisibilityByAdmin(hidden.getId(), "PUBLISHED");
        assertEquals("PUBLISHED", restored.visibility());
        assertNotNull(hidden.getPublishedAt());
    }

    @Test
    void adminCannotUseOtherTransitions() {
        Course draft = course(CourseStatus.DRAFT);
        when(courses.findById(draft.getId())).thenReturn(Optional.of(draft));
        assertCode("INVALID_VISIBILITY_CHANGE",
                () -> adapter.changeVisibilityByAdmin(draft.getId(), "PUBLISHED"));

        Course published = course(CourseStatus.PUBLISHED);
        when(courses.findById(published.getId())).thenReturn(Optional.of(published));
        assertCode("INVALID_VISIBILITY_CHANGE",
                () -> adapter.changeVisibilityByAdmin(published.getId(), "DRAFT"));

        assertCode("VALIDATION_ERROR",
                () -> adapter.changeVisibilityByAdmin(published.getId(), " "));
        assertCode("COURSE_NOT_FOUND",
                () -> adapter.changeVisibilityByAdmin(UUID.randomUUID(), "HIDDEN"));
    }

    @Test
    void sameAdminVisibilityIsANoOp() {
        Course course = course(CourseStatus.PUBLISHED);
        when(courses.findById(course.getId())).thenReturn(Optional.of(course));

        CourseRef ref = adapter.changeVisibilityByAdmin(course.getId(), "PUBLISHED");

        assertEquals("PUBLISHED", ref.visibility());
    }

    @Test
    void canManageCourseAndCanGradeFollowPolicyChangesWithoutChangingAdapterCode() {
        UUID courseId = UUID.randomUUID();
        UUID assistant = UUID.randomUUID();
        when(courses.existsByIdAndInstructorId(courseId, owner)).thenReturn(true);
        when(courses.existsByIdAndInstructorId(courseId, assistant)).thenReturn(false);
        when(teamMembers.findByCourseIdAndUserId(courseId, assistant))
                .thenReturn(Optional.of(new CourseTeamMember(courseId, assistant, false, owner)));

        RbacTables seed = RbacTestPolicies.seededTables();
        List<RbacTables.Grant> modifiedGrants = new java.util.ArrayList<>();
        for (RbacTables.Grant grant : seed.grants()) {
            boolean revokeOwner = grant.roleCode().equals("COURSE_ADMIN")
                    && (grant.permissionCode().equals("course:update")
                            || grant.permissionCode().equals("assessment:grade"));
            if (!revokeOwner) {
                modifiedGrants.add(grant);
            }
        }
        modifiedGrants.add(new RbacTables.Grant("INSTRUCTOR", "course:update"));
        modifiedGrants.add(new RbacTables.Grant("INSTRUCTOR", "assessment:grade"));
        AccessPolicy customPolicy = new AccessPolicy(RolePermissionRegistry.fromTables(
                new RbacTables(seed.roles(), seed.permissions(), modifiedGrants)));
        CourseApiAdapter customAdapter = new CourseApiAdapter(courses, lessons, teamMembers, customPolicy);

        assertFalse(customAdapter.canManageCourse(courseId, owner));
        assertFalse(customAdapter.canGrade(courseId, owner));
        assertTrue(customAdapter.canManageCourse(courseId, assistant));
        assertTrue(customAdapter.canGrade(courseId, assistant));
        assertEquals(CourseRoles.NONE, customAdapter.courseRolesOf(null, owner));
        assertEquals(CourseRoles.NONE, customAdapter.courseRolesOf(courseId, null));
    }
}
