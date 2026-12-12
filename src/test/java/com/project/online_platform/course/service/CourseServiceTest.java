package com.project.online_platform.course.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import com.project.online_platform.course.dto.request.CreateCourseRequest;
import com.project.online_platform.course.dto.request.UpdateCourseRequest;
import com.project.online_platform.course.dto.response.CourseResponse;
import com.project.online_platform.course.dto.response.InstructorCourseItem;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.entity.CategoryEntity;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseLevel;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.mapper.CourseMapper;
import com.project.online_platform.course.repository.CategoryRepository;
import com.project.online_platform.course.repository.CourseRepository;
import com.project.online_platform.course.repository.CourseTeamMemberRepository;
import com.project.online_platform.course.repository.LessonRepository;
import com.project.online_platform.course.repository.SectionRepository;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.shared.security.rbac.RbacTestPolicies;

/**
 * UC-CRS-03 Create and edit course, UC-CRS-06 Change visibility, UC-CRS-07 My courses.
 * Mockito only: these tests prove the branching of the service. Locks, versions and constraints are proved in
 * {@code CourseConcurrencyPostgresTest}.
 */
class CourseServiceTest {

    private final CourseRepository courses = org.mockito.Mockito.mock(CourseRepository.class);
    private final CategoryRepository categories = org.mockito.Mockito.mock(CategoryRepository.class);
    private final SectionRepository sections = org.mockito.Mockito.mock(SectionRepository.class);
    private final LessonRepository lessons = org.mockito.Mockito.mock(LessonRepository.class);
    private final CourseTeamMemberRepository teamMembers = org.mockito.Mockito.mock(CourseTeamMemberRepository.class);
    // Real access rules over the default permission matrix; the repositories are mocks (an unknown user has no team row).
    private final CourseAccess access = new CourseAccess(courses, teamMembers, RbacTestPolicies.seededPolicy());
    private final CourseService service = new CourseService(courses, categories, new CourseMapper(), access,
            new CoursePublishPolicy(sections, lessons));

    private final UUID owner = UUID.randomUUID();
    private final UUID otherUser = UUID.randomUUID();
    private final UUID categoryId = UUID.randomUUID();
    private CategoryEntity category;

    @BeforeEach
    void setUp() {
        category = category(categoryId, CategoryStatus.PUBLIC);
        // The assignment path reads the category under FOR SHARE; the mock stands in for that query.
        when(categories.findByIdForShare(categoryId)).thenReturn(Optional.of(category));
        when(courses.saveAndFlush(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static CategoryEntity category(UUID id, CategoryStatus status) {
        CategoryEntity result = new CategoryEntity();
        result.setId(id);
        result.setTitle("Programming");
        result.setSlug("programming-" + id);
        result.setStatus(status);
        return result;
    }

    /** A stored course at version 7; the row is returned by the FOR UPDATE query used by the write paths. */
    private Course course(CourseStatus status) {
        Course course = new Course();
        course.setId(UUID.randomUUID());
        course.setTitle("Java");
        course.setSlug("java");
        course.setDescription("Description");
        course.setCategory(category);
        course.setInstructorId(owner);
        course.setStatus(status);
        course.setLevel(CourseLevel.BEGINNER);
        course.setVersion(7);
        when(courses.findByIdForUpdate(course.getId())).thenReturn(Optional.of(course));
        return course;
    }

    private static UpdateCourseRequest update(String title, UUID newCategoryId, Long expectedVersion) {
        return new UpdateCourseRequest(title, null, null, null, null, null, newCategoryId, expectedVersion);
    }

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    private CreateCourseRequest createRequest() {
        return new CreateCourseRequest("Lập trình Java", "Khóa học nền tảng", "Description",
                CourseLevel.INTERMEDIATE, null, null, categoryId);
    }

    /** A unique violation as Spring reports it: Hibernate exception (constraint name) wrapping the driver error. */
    private static DataIntegrityViolationException uniqueViolation(String constraint) {
        SQLException driver = new SQLException(
                "duplicate key value violates unique constraint \"" + constraint + "\"", "23505");
        return new DataIntegrityViolationException("could not execute statement",
                new ConstraintViolationException("could not execute statement", driver, constraint));
    }

    // ---------------------------------------------------------------- thumbnail URL

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "javascript:alert(1)", "data:image/png;base64,AAAA", "file:///etc/passwd",
            "https://trusted.example.com@evil.example/x.png", "/relative/path.png", "http:///no-host.png",
            "ftp://example.com/x.png", "https://example.com:99999/x.png" })
    void createCourseRefusesAThumbnailThatIsNotAnHttpUrl(String unsafe) {
        CreateCourseRequest request = new CreateCourseRequest("Java", null, null, CourseLevel.BEGINNER, null, unsafe,
                categoryId);

        assertCode("VALIDATION_ERROR", () -> service.createCourse(owner, request));
        verify(courses, never()).saveAndFlush(any(Course.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "javascript:alert(1)", "data:image/png;base64,AAAA", "file:///etc/passwd",
            "https://trusted.example.com@evil.example/x.png" })
    void updateCourseRefusesAThumbnailThatIsNotAnHttpUrlAndChangesNothing(String unsafe) {
        Course stored = course(CourseStatus.DRAFT);
        UpdateCourseRequest request = new UpdateCourseRequest(null, null, null, null, null, unsafe, null, 7L);

        assertCode("VALIDATION_ERROR", () -> service.updateCourse(owner, stored.getId(), request));
        assertEquals(null, stored.getThumbnailUrl());
    }

    @Test
    void aValidThumbnailIsStoredTrimmedAndABlankOneMeansNoThumbnail() {
        CourseResponse withUrl = service.createCourse(owner, new CreateCourseRequest("Java", null, null,
                CourseLevel.BEGINNER, null, " https://cdn.example.com/a.png ", categoryId));
        CourseResponse blank = service.createCourse(owner, new CreateCourseRequest("Java 2", null, null,
                CourseLevel.BEGINNER, null, "   ", categoryId));

        assertEquals("https://cdn.example.com/a.png", withUrl.thumbnailUrl());
        assertEquals(null, blank.thumbnailUrl());
    }

    // ---------------------------------------------------------------- create

    @Test
    void createCourseStartsAsDraftAndUsesUniqueSlug() {
        when(courses.existsBySlug("lap-trinh-java")).thenReturn(true);

        CourseResponse response = service.createCourse(owner, createRequest());

        assertEquals(CourseStatus.DRAFT, response.status());
        assertEquals("Khóa học nền tảng", response.subtitle());
        assertEquals("lap-trinh-java-2", response.slug());
        assertEquals(CourseLevel.INTERMEDIATE, response.level());
        assertEquals(owner, response.instructorId());
        assertEquals("Programming", response.categoryTitle());
        assertEquals(false, response.hiddenByAdmin());
    }

    @Test
    void createCourseRefusesAPrivateCategory() {
        category.setStatus(CategoryStatus.PRIVATE);

        assertCode("VALIDATION_ERROR", () -> service.createCourse(owner, createRequest()));

        verify(courses, never()).saveAndFlush(any(Course.class));
    }

    @Test
    void createCourseReportsAMissingCategory() {
        UUID unknown = UUID.randomUUID();
        when(categories.findByIdForShare(unknown)).thenReturn(Optional.empty());

        assertCode("CATEGORY_NOT_FOUND", () -> service.createCourse(owner, new CreateCourseRequest(
                "Java", null, null, CourseLevel.BEGINNER, null, null, unknown)));
    }

    @Test
    void aSlugRaceBecomesSlugConflictInsteadOfAGenericError() {
        when(courses.saveAndFlush(any(Course.class))).thenThrow(uniqueViolation("uk_courses_slug"));

        assertCode("SLUG_CONFLICT", () -> service.createCourse(owner, createRequest()));
    }

    @Test
    void anotherConstraintFailureOnCreateIsRethrownUnchanged() {
        // A foreign key failure must not be mislabelled as a slug conflict.
        DataIntegrityViolationException foreignKey = new DataIntegrityViolationException("fk",
                new ConstraintViolationException("fk", new SQLException("violates foreign key", "23503"),
                        "fk_courses_instructor"));
        when(courses.saveAndFlush(any(Course.class))).thenThrow(foreignKey);

        DataIntegrityViolationException thrown = assertThrows(DataIntegrityViolationException.class,
                () -> service.createCourse(owner, createRequest()));

        assertSame(foreignKey, thrown);
    }

    @Test
    void aDifferentUniqueConstraintOnCreateIsNotASlugConflict() {
        DataIntegrityViolationException other = uniqueViolation("uk_something_else");
        when(courses.saveAndFlush(any(Course.class))).thenThrow(other);

        assertSame(other, assertThrows(DataIntegrityViolationException.class,
                () -> service.createCourse(owner, createRequest())));
    }

    // ---------------------------------------------------------------- ownership

    @Test
    void onlyTheOwnerCanReadOrEditACourse() {
        Course course = course(CourseStatus.DRAFT);
        when(courses.findById(course.getId())).thenReturn(Optional.of(course));

        assertCode("COURSE_FORBIDDEN", () -> service.getCourse(otherUser, course.getId()));
        assertCode("COURSE_FORBIDDEN", () -> service.updateCourse(otherUser, course.getId(),
                update("Hacked", null, 7L)));
        assertCode("COURSE_NOT_FOUND", () -> service.getCourse(owner, UUID.randomUUID()));
        verify(courses, never()).saveAndFlush(any(Course.class));
    }

    @Test
    void anUnknownCourseIsNotFoundOnTheWritePaths() {
        UUID unknown = UUID.randomUUID();
        when(courses.findByIdForUpdate(unknown)).thenReturn(Optional.empty());

        assertCode("COURSE_NOT_FOUND", () -> service.updateCourse(owner, unknown, update("x", null, 0L)));
        assertCode("COURSE_NOT_FOUND",
                () -> service.changeVisibility(owner, unknown, CourseStatus.PUBLISHED, 0L));
    }

    @Test
    void ownershipIsCheckedBeforeTheVersion() {
        Course course = course(CourseStatus.DRAFT);

        // A stranger with a wrong version learns "forbidden", not "version conflict".
        assertCode("COURSE_FORBIDDEN", () -> service.updateCourse(otherUser, course.getId(),
                update("x", null, 999L)));
        assertCode("COURSE_FORBIDDEN", () -> service.changeVisibility(otherUser, course.getId(),
                CourseStatus.PUBLISHED, 999L));
    }

    // ---------------------------------------------------------------- update + category rule

    @Test
    void updateChangesTheGivenFieldsAndReturnsTheStoredVersion() {
        Course course = course(CourseStatus.DRAFT);

        CourseResponse response = service.updateCourse(owner, course.getId(), update("  New title  ", null, 7L));

        assertEquals("New title", response.title());
        assertEquals("java", response.slug(), "the slug stays stable after creation");
        assertEquals(7L, response.version());
        verify(courses).saveAndFlush(course);
    }

    @Test
    void anOutdatedVersionOnUpdateIsAConflictAndChangesNothing() {
        Course course = course(CourseStatus.DRAFT);

        assertCode("COURSE_VERSION_CONFLICT",
                () -> service.updateCourse(owner, course.getId(), update("Late edit", null, 6L)));

        assertEquals("Java", course.getTitle());
        verify(courses, never()).saveAndFlush(any(Course.class));
        verifyNoInteractions(categories);
    }

    @Test
    void aMissingExpectedVersionIsAValidationError() {
        Course course = course(CourseStatus.DRAFT);

        assertCode("VALIDATION_ERROR", () -> service.updateCourse(owner, course.getId(), update("x", null, null)));
        assertCode("VALIDATION_ERROR", () -> service.changeVisibility(owner, course.getId(),
                CourseStatus.PUBLISHED, null));
    }

    @Test
    void anOptimisticLockFailureAtFlushIsReportedAsAVersionConflict() {
        Course course = course(CourseStatus.DRAFT);
        when(courses.saveAndFlush(any(Course.class)))
                .thenThrow(new ObjectOptimisticLockingFailureException(Course.class, course.getId()));

        assertCode("COURSE_VERSION_CONFLICT",
                () -> service.updateCourse(owner, course.getId(), update("Other", null, 7L)));
    }

    @Test
    void sendingBackTheCurrentCategoryIsAllowedEvenWhenItIsNowPrivate() {
        Course course = course(CourseStatus.PUBLISHED);
        category.setStatus(CategoryStatus.PRIVATE);

        CourseResponse response = service.updateCourse(owner, course.getId(), update("Renamed", categoryId, 7L));

        assertEquals("Renamed", response.title());
        assertEquals(categoryId, response.categoryId());
        // Same category: no lock and no visibility check needed.
        verify(categories, never()).findByIdForShare(any());
    }

    @Test
    void movingToAnotherPrivateCategoryIsRefused() {
        Course course = course(CourseStatus.DRAFT);
        UUID privateId = UUID.randomUUID();
        when(categories.findByIdForShare(privateId))
                .thenReturn(Optional.of(category(privateId, CategoryStatus.PRIVATE)));

        assertCode("VALIDATION_ERROR",
                () -> service.updateCourse(owner, course.getId(), update(null, privateId, 7L)));

        assertEquals(categoryId, course.getCategory().getId());
        verify(courses, never()).saveAndFlush(any(Course.class));
    }

    @Test
    void movingToAnotherPublicCategoryWorks() {
        Course course = course(CourseStatus.DRAFT);
        UUID otherId = UUID.randomUUID();
        when(categories.findByIdForShare(otherId))
                .thenReturn(Optional.of(category(otherId, CategoryStatus.PUBLIC)));

        CourseResponse response = service.updateCourse(owner, course.getId(), update(null, otherId, 7L));

        assertEquals(otherId, response.categoryId());
    }

    @Test
    void movingToAnUnknownCategoryIsNotFound() {
        Course course = course(CourseStatus.DRAFT);
        UUID unknown = UUID.randomUUID();
        when(categories.findByIdForShare(unknown)).thenReturn(Optional.empty());

        assertCode("CATEGORY_NOT_FOUND",
                () -> service.updateCourse(owner, course.getId(), update(null, unknown, 7L)));
    }

    @Test
    void aBlankTitleIsRefusedAfterTheVersionCheck() {
        Course course = course(CourseStatus.DRAFT);

        assertCode("VALIDATION_ERROR", () -> service.updateCourse(owner, course.getId(), update("   ", null, 7L)));
    }

    // ---------------------------------------------------------------- visibility

    @Test
    void publishRequiresChapterAndLessonWithMaterial() {
        Course course = course(CourseStatus.DRAFT);
        when(sections.countByCourseId(course.getId())).thenReturn(0L);

        assertCode("COURSE_NOT_READY_TO_PUBLISH",
                () -> service.changeVisibility(owner, course.getId(), CourseStatus.PUBLISHED, 7L));

        when(sections.countByCourseId(course.getId())).thenReturn(1L);
        when(lessons.countWithMaterialByCourseId(course.getId())).thenReturn(0L);
        assertCode("COURSE_NOT_READY_TO_PUBLISH",
                () -> service.changeVisibility(owner, course.getId(), CourseStatus.PUBLISHED, 7L));
    }

    @Test
    void publishHideAndRestoreKeepTheFirstPublishedDate() {
        Course course = course(CourseStatus.DRAFT);
        when(sections.countByCourseId(course.getId())).thenReturn(1L);
        when(lessons.countWithMaterialByCourseId(course.getId())).thenReturn(1L);

        CourseResponse published = service.changeVisibility(owner, course.getId(), CourseStatus.PUBLISHED, 7L);
        assertEquals(CourseStatus.PUBLISHED, published.status());
        assertNotNull(published.publishedAt());
        Instant firstPublishedAt = published.publishedAt();

        // The mock does not bump the version like Hibernate does, so the version stays 7 throughout.
        CourseResponse hidden = service.changeVisibility(owner, course.getId(), CourseStatus.HIDDEN, 7L);
        assertEquals(CourseStatus.HIDDEN, hidden.status());

        CourseResponse restored = service.changeVisibility(owner, course.getId(), CourseStatus.PUBLISHED, 7L);
        assertEquals(CourseStatus.PUBLISHED, restored.status());
        assertEquals(firstPublishedAt, restored.publishedAt());
    }

    @Test
    void invalidVisibilityChangesAreRejected() {
        Course published = course(CourseStatus.PUBLISHED);
        assertCode("INVALID_VISIBILITY_CHANGE",
                () -> service.changeVisibility(owner, published.getId(), CourseStatus.DRAFT, 7L));
        assertCode("VALIDATION_ERROR",
                () -> service.changeVisibility(owner, published.getId(), null, 7L));

        Course draft = course(CourseStatus.DRAFT);
        assertCode("INVALID_VISIBILITY_CHANGE",
                () -> service.changeVisibility(owner, draft.getId(), CourseStatus.HIDDEN, 7L));

        assertCode("COURSE_FORBIDDEN",
                () -> service.changeVisibility(otherUser, published.getId(), CourseStatus.HIDDEN, 7L));
    }

    @Test
    void sameVisibilityIsANoOp() {
        Course course = course(CourseStatus.PUBLISHED);

        CourseResponse response = service.changeVisibility(owner, course.getId(), CourseStatus.PUBLISHED, 7L);

        assertEquals(CourseStatus.PUBLISHED, response.status());
        verify(courses, never()).saveAndFlush(any(Course.class));
    }

    @Test
    void anOutdatedVersionOnVisibilityIsAConflict() {
        Course course = course(CourseStatus.PUBLISHED);

        assertCode("COURSE_VERSION_CONFLICT",
                () -> service.changeVisibility(owner, course.getId(), CourseStatus.HIDDEN, 3L));

        assertEquals(CourseStatus.PUBLISHED, course.getStatus());
        verify(courses, never()).saveAndFlush(any(Course.class));
    }

    @Test
    void theVersionIsCheckedBeforeTheVisibilityRules() {
        // A DRAFT course cannot be hidden, but with an outdated version the caller must hear "version" first.
        Course draft = course(CourseStatus.DRAFT);

        assertCode("COURSE_VERSION_CONFLICT",
                () -> service.changeVisibility(owner, draft.getId(), CourseStatus.HIDDEN, 1L));
    }

    @Test
    void anAdministratorHideBlocksTheOwnerFromRestoring() {
        Course course = course(CourseStatus.HIDDEN);
        course.setHiddenByAdmin(true);

        assertCode("COURSE_HIDDEN_BY_ADMIN",
                () -> service.changeVisibility(owner, course.getId(), CourseStatus.PUBLISHED, 7L));

        assertEquals(CourseStatus.HIDDEN, course.getStatus());
        verify(courses, never()).saveAndFlush(any(Course.class));
        verifyNoInteractions(sections, lessons);
    }

    @Test
    void askingForTheStateAnAdministratorHidCourseAlreadyHasReturnsItUnchanged() {
        Course course = course(CourseStatus.HIDDEN);
        course.setHiddenByAdmin(true);

        CourseResponse response = service.changeVisibility(owner, course.getId(), CourseStatus.HIDDEN, 7L);

        assertEquals(CourseStatus.HIDDEN, response.status());
        assertTrue(response.hiddenByAdmin());
    }

    @Test
    void anOutdatedVersionWinsOverTheAdministratorHide() {
        Course course = course(CourseStatus.HIDDEN);
        course.setHiddenByAdmin(true);

        assertCode("COURSE_VERSION_CONFLICT",
                () -> service.changeVisibility(owner, course.getId(), CourseStatus.PUBLISHED, 2L));
    }

    // ---------------------------------------------------------------- list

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
