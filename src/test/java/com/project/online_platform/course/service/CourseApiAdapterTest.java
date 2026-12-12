package com.project.online_platform.course.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
import com.project.online_platform.course.LessonMaterial;
import com.project.online_platform.course.LessonRef;
import com.project.online_platform.course.VisibilityChange;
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
import com.project.online_platform.user.UserApi;

/** The Course contract consumed by the Learning and Administration modules. */
class CourseApiAdapterTest {

    private final CourseRepository courses = mock(CourseRepository.class);
    private final LessonRepository lessons = mock(LessonRepository.class);
    private final CourseTeamMemberRepository teamMembers = mock(CourseTeamMemberRepository.class);
    private final CoursePublishPolicy publishPolicy = mock(CoursePublishPolicy.class);
    private final UserApi users = mock(UserApi.class);
    private final CourseApiAdapter adapter = new CourseApiAdapter(courses, lessons, teamMembers,
            RbacTestPolicies.seededPolicy(), publishPolicy, users);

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
    void findLessonMaterialReturnsTheUrlAndTextOfTheLessonInItsCourse() {
        Course course = course(CourseStatus.PUBLISHED);
        Lesson lesson = lesson(section(course));
        lesson.setContentUrl("https://cdn.example.test/video.mp4");
        lesson.setContent("Notes");
        when(lessons.findById(lesson.getId())).thenReturn(Optional.of(lesson));

        LessonMaterial material = adapter.findLessonMaterial(course.getId(), lesson.getId()).orElseThrow();

        assertEquals(lesson.getId(), material.lessonId());
        assertEquals(course.getId(), material.courseId());
        assertEquals("https://cdn.example.test/video.mp4", material.contentUrl());
        assertEquals("Notes", material.content());
    }

    @Test
    void findLessonMaterialKeepsMissingFieldsNull() {
        Course course = course(CourseStatus.PUBLISHED);
        Lesson lesson = lesson(section(course));
        when(lessons.findById(lesson.getId())).thenReturn(Optional.of(lesson));

        LessonMaterial material = adapter.findLessonMaterial(course.getId(), lesson.getId()).orElseThrow();

        assertEquals(null, material.contentUrl());
        assertEquals(null, material.content());
    }

    @Test
    void findLessonMaterialIsAbsentWhenTheLessonBelongsToAnotherCourseOrDoesNotExist() {
        Course course = course(CourseStatus.PUBLISHED);
        Lesson lesson = lesson(section(course));
        lesson.setContent("Secret of another course");
        when(lessons.findById(lesson.getId())).thenReturn(Optional.of(lesson));

        assertTrue(adapter.findLessonMaterial(UUID.randomUUID(), lesson.getId()).isEmpty());
        assertTrue(adapter.findLessonMaterial(course.getId(), UUID.randomUUID()).isEmpty());
        assertTrue(adapter.findLessonMaterial(null, lesson.getId()).isEmpty());
        assertTrue(adapter.findLessonMaterial(course.getId(), null).isEmpty());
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
    void searchResolvesEveryOwnerNameWithOneBatchedLookup() {
        Course first = course(CourseStatus.PUBLISHED);
        Course second = course(CourseStatus.PUBLISHED);
        Course third = course(CourseStatus.PUBLISHED);
        third.setInstructorId(first.getInstructorId());
        when(courses.findAll(org.mockito.ArgumentMatchers.<Specification<Course>>any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(first, second, third), PageRequest.of(0, 10), 3));
        when(users.displayNames(any())).thenReturn(Map.of(first.getInstructorId(), "Ada Lovelace"));

        Page<CourseRef> result = adapter.searchCourses(null, null, PageRequest.of(0, 10));

        assertEquals("Ada Lovelace", result.getContent().get(0).ownerName());
        // A name that cannot be resolved (deleted owner) is null, never an error.
        assertEquals(null, result.getContent().get(1).ownerName());
        assertEquals("Ada Lovelace", result.getContent().get(2).ownerName());
        verify(users, times(1)).displayNames(any());
    }

    @Test
    void findCourseAndFindCoursesCarryTheOwnerName() {
        Course course = course(CourseStatus.PUBLISHED);
        when(courses.findById(course.getId())).thenReturn(Optional.of(course));
        when(courses.findAllById(List.of(course.getId()))).thenReturn(List.of(course));
        when(users.displayNames(any())).thenReturn(Map.of(course.getInstructorId(), "Grace Hopper"));

        assertEquals("Grace Hopper", adapter.findCourse(course.getId()).orElseThrow().ownerName());
        assertEquals("Grace Hopper", adapter.findCourses(List.of(course.getId())).get(course.getId()).ownerName());
    }

    /** The administrator path decides on the locked row: every test stubs the FOR UPDATE load, never findById. */
    private Course lockedCourse(CourseStatus status, boolean hiddenByAdmin) {
        Course course = course(status);
        course.setHiddenByAdmin(hiddenByAdmin);
        when(courses.findByIdForUpdate(course.getId())).thenReturn(Optional.of(course));
        when(courses.saveAndFlush(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));
        return course;
    }

    @Test
    void hidingAPublishedCourseSetsTheAdminFlagAndReportsAChange() {
        Course course = lockedCourse(CourseStatus.PUBLISHED, false);

        VisibilityChange result = adapter.changeVisibilityByAdmin(course.getId(), "HIDDEN");

        assertTrue(result.changed());
        assertEquals("HIDDEN", result.course().visibility());
        assertEquals(CourseStatus.HIDDEN, course.getStatus());
        // The flag is what stops the owner from undoing the hide.
        assertTrue(course.isHiddenByAdmin());
        // The versioned write path (saveAndFlush) is used, not a plain save, so the version moves at once.
        verify(courses).saveAndFlush(course);
    }

    @Test
    void anAdminCannotHideADraft() {
        Course draft = lockedCourse(CourseStatus.DRAFT, false);

        assertCode("INVALID_VISIBILITY_CHANGE", () -> adapter.changeVisibilityByAdmin(draft.getId(), "hidden"));

        assertEquals(CourseStatus.DRAFT, draft.getStatus());
        assertFalse(draft.isHiddenByAdmin());
        verify(courses, never()).saveAndFlush(any(Course.class));
    }

    @Test
    void restoringACourseHiddenByAnAdminPublishesItAndClearsTheFlag() {
        Course hidden = lockedCourse(CourseStatus.HIDDEN, true);
        when(publishPolicy.isPublishable(hidden.getId())).thenReturn(true);

        VisibilityChange result = adapter.changeVisibilityByAdmin(hidden.getId(), "PUBLISHED");

        assertTrue(result.changed());
        assertEquals("PUBLISHED", result.course().visibility());
        assertFalse(hidden.isHiddenByAdmin());
        assertNotNull(hidden.getPublishedAt());
        verify(courses).saveAndFlush(hidden);
    }

    @Test
    void restoringKeepsAnExistingPublishedAt() {
        Course hidden = lockedCourse(CourseStatus.HIDDEN, true);
        java.time.Instant first = java.time.Instant.parse("2026-01-01T00:00:00Z");
        hidden.setPublishedAt(first);
        when(publishPolicy.isPublishable(hidden.getId())).thenReturn(true);

        adapter.changeVisibilityByAdmin(hidden.getId(), "PUBLISHED");

        assertEquals(first, hidden.getPublishedAt());
    }

    @Test
    void anAdminCannotRestoreACourseTheOwnerHid() {
        // Decision Q2: hidden_by_admin is false, so this hide was the owner's own.
        Course ownerHidden = lockedCourse(CourseStatus.HIDDEN, false);

        assertCode("COURSE_NOT_HIDDEN_BY_ADMIN",
                () -> adapter.changeVisibilityByAdmin(ownerHidden.getId(), "PUBLISHED"));

        assertEquals(CourseStatus.HIDDEN, ownerHidden.getStatus());
        verify(courses, never()).saveAndFlush(any(Course.class));
        // Refused before the publish rule was even consulted.
        verifyNoInteractions(publishPolicy);
    }

    @Test
    void anAdminCannotRestoreACourseWithoutPublishableContent() {
        Course hidden = lockedCourse(CourseStatus.HIDDEN, true);
        when(publishPolicy.isPublishable(hidden.getId())).thenReturn(false);

        assertCode("COURSE_NOT_READY_TO_PUBLISH",
                () -> adapter.changeVisibilityByAdmin(hidden.getId(), "PUBLISHED"));

        assertEquals(CourseStatus.HIDDEN, hidden.getStatus());
        // The refusal leaves the hide in force, flag included.
        assertTrue(hidden.isHiddenByAdmin());
        verify(courses, never()).saveAndFlush(any(Course.class));
    }

    @Test
    void adminCannotUseOtherTransitions() {
        Course draft = lockedCourse(CourseStatus.DRAFT, false);
        assertCode("INVALID_VISIBILITY_CHANGE",
                () -> adapter.changeVisibilityByAdmin(draft.getId(), "PUBLISHED"));

        Course published = lockedCourse(CourseStatus.PUBLISHED, false);
        assertCode("INVALID_VISIBILITY_CHANGE",
                () -> adapter.changeVisibilityByAdmin(published.getId(), "DRAFT"));

        assertCode("VALIDATION_ERROR",
                () -> adapter.changeVisibilityByAdmin(published.getId(), " "));
        assertCode("VALIDATION_ERROR",
                () -> adapter.changeVisibilityByAdmin(published.getId(), "SECRET"));
        assertCode("COURSE_NOT_FOUND",
                () -> adapter.changeVisibilityByAdmin(UUID.randomUUID(), "HIDDEN"));
    }

    @Test
    void repeatingTheCurrentVisibilityReportsNoChangeAndWritesNothing() {
        Course published = lockedCourse(CourseStatus.PUBLISHED, false);
        Course hidden = lockedCourse(CourseStatus.HIDDEN, true);

        VisibilityChange sameAsPublished = adapter.changeVisibilityByAdmin(published.getId(), "PUBLISHED");
        VisibilityChange sameAsHidden = adapter.changeVisibilityByAdmin(hidden.getId(), "HIDDEN");

        assertFalse(sameAsPublished.changed());
        assertEquals("PUBLISHED", sameAsPublished.course().visibility());
        assertFalse(sameAsHidden.changed());
        assertEquals("HIDDEN", sameAsHidden.course().visibility());
        // A repeat must not touch the row, or the version would move and the owner's form would go stale for nothing.
        verify(courses, never()).saveAndFlush(any(Course.class));
        verifyNoInteractions(publishPolicy);
    }

    @Test
    void theCourseRowIsLockedBeforeTheDecision() {
        Course published = lockedCourse(CourseStatus.PUBLISHED, false);

        adapter.changeVisibilityByAdmin(published.getId(), "HIDDEN");

        verify(courses).findByIdForUpdate(published.getId());
        // A plain read would let two administrators decide on the same stale state.
        verify(courses, never()).findById(any());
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
        CourseApiAdapter customAdapter = new CourseApiAdapter(courses, lessons, teamMembers, customPolicy,
                publishPolicy, users);

        assertFalse(customAdapter.canManageCourse(courseId, owner));
        assertFalse(customAdapter.canGrade(courseId, owner));
        assertTrue(customAdapter.canManageCourse(courseId, assistant));
        assertTrue(customAdapter.canGrade(courseId, assistant));
        assertEquals(CourseRoles.NONE, customAdapter.courseRolesOf(null, owner));
        assertEquals(CourseRoles.NONE, customAdapter.courseRolesOf(courseId, null));
    }
}
