package com.project.online_platform.course.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.project.online_platform.course.dto.request.CreateCategoryRequest;
import com.project.online_platform.course.dto.request.CreateSectionRequest;
import com.project.online_platform.course.dto.request.UpdateCourseRequest;
import com.project.online_platform.course.dto.request.UpdateLessonRequest;
import com.project.online_platform.course.dto.response.CategoryResponse;
import com.project.online_platform.course.dto.response.CourseResponse;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.dto.response.SectionResponse;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.entity.CourseLevel;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.exception.CourseErrors;
import com.project.online_platform.course.service.CategoryService;
import com.project.online_platform.course.service.CourseContentService;
import com.project.online_platform.course.service.CourseService;
import com.project.online_platform.shared.config.ClockConfig;
import com.project.online_platform.shared.security.AccountSession;
import com.project.online_platform.shared.security.AccountSessionLookup;
import com.project.online_platform.shared.security.CurrentUserProvider;
import com.project.online_platform.shared.security.SecurityConfig;
import com.project.online_platform.shared.security.jwt.JwtConfig;
import com.project.online_platform.shared.security.jwt.JwtUtils;
import com.project.online_platform.shared.security.rbac.JwtPermissionAuthoritiesConverter;
import com.project.online_platform.shared.security.rbac.RbacTestPolicies;

/**
 * HTTP contract of the category and instructor-course controllers behind the real security filter chain and real
 * JWT verification (same set-up as {@code SecurityConfigTest}); the services are mocks, so no database is used.
 * Go equivalent: {@code httptest} requests through the real middleware stack into the handlers, with the use-case
 * layer replaced by fakes.
 */
@WebMvcTest(controllers = { CategoryController.class, AdminCategoryController.class,
        InstructorCourseController.class, InstructorContentController.class })
@Import({ SecurityConfig.class, JwtConfig.class, ClockConfig.class, JwtUtils.class, CurrentUserProvider.class })
@TestPropertySource(properties = {
        // Fixed test-only key (32 bytes of Base64); never used outside tests.
        "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.jwt.issuer=online-platform",
        "app.jwt.access-token-ttl=15m",
        "app.jwt.refresh-token-ttl=7d" })
class CourseControllersMvcTest {

    /** The web slice has no user module; an empty UserDetailsService keeps Spring Security's wiring complete. */
    @TestConfiguration
    static class NoUsersConfig {

        @Bean
        UserDetailsService noUsers() {
            return username -> {
                throw new UsernameNotFoundException("no users in this test");
            };
        }

        @Bean
        PasswordEncoder passwordEncoder() {
            return new BCryptPasswordEncoder(4);
        }

        @Bean
        JwtPermissionAuthoritiesConverter jwtPermissionAuthoritiesConverter() {
            return new JwtPermissionAuthoritiesConverter(RbacTestPolicies.seededPolicy());
        }
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JwtUtils jwtUtils;

    @MockitoBean
    private CategoryService categoryService;
    @MockitoBean
    private CourseService courseService;
    @MockitoBean
    private CourseContentService contentService;
    @MockitoBean
    private AccountSessionLookup sessions;

    private final UUID userId = UUID.randomUUID();
    private final UUID courseId = UUID.randomUUID();

    @BeforeEach
    void activeAccountSession() {
        when(sessions.find(any(UUID.class))).thenReturn(Optional.of(new AccountSession(false, 0)));
    }

    private String bearer(String role) {
        return "Bearer " + jwtUtils.generateAccessToken(userId, "someone@example.com", List.of(role), 0);
    }

    private CourseResponse courseResponse(long version) {
        return new CourseResponse(courseId, "Java", null, "java", null, null, null, CourseLevel.BEGINNER,
                CourseStatus.DRAFT, UUID.randomUUID(), "Programming", userId, Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T00:00:00Z"), null, version, false);
    }

    // ---------------------------------------------------------------- category delete is gone

    @Test
    void deletingACategoryHasNoHandlerAnymoreEvenForAnAdministrator() throws Exception {
        // Recorded actual behaviour: an authenticated request to the removed route gets 404 (no mapping at all,
        // not 405, because no other method is mapped on /api/v1/categories/{id}).
        mvc.perform(delete("/api/v1/categories/{id}", UUID.randomUUID())
                        .header(HttpHeaders.AUTHORIZATION, bearer("ADMIN")))
                .andExpect(status().isNotFound());

        verifyNoInteractions(categoryService);
    }

    // ---------------------------------------------------------------- admin category list

    @Test
    void theAdminCategoryListIsForbiddenForAPlainUser() throws Exception {
        mvc.perform(get("/api/v1/admin/categories").header(HttpHeaders.AUTHORIZATION, bearer("USER")))
                .andExpect(status().isForbidden())
                // 403 now comes from @PreAuthorize("hasAuthority('category:manage')"), answered by the
                // security chain with the shared Problem Details shape (it used to be the service-level ADMIN_ONLY).
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        verifyNoInteractions(categoryService);
    }

    @Test
    void theAdminCategoryListNeedsAToken() throws Exception {
        mvc.perform(get("/api/v1/admin/categories")).andExpect(status().isUnauthorized());
    }

    @Test
    void anAdministratorGetsAPageOfCategoriesWithoutAFilter() throws Exception {
        UUID categoryId = UUID.randomUUID();
        CategoryResponse hidden = new CategoryResponse(categoryId, "Music", null, CategoryStatus.PRIVATE, "music",
                Instant.parse("2026-01-01T00:00:00Z"), userId);
        when(categoryService.listAllForAdmin(null, 0, 20))
                .thenReturn(new PageResponse<>(List.of(hidden), new PageResponse.PageMeta(20, 0, 1, 1)));

        mvc.perform(get("/api/v1/admin/categories").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(categoryId.toString()))
                .andExpect(jsonPath("$.content[0].status").value("PRIVATE"))
                .andExpect(jsonPath("$.page.totalElements").value(1));
    }

    @Test
    void theVisibilityFilterAndPagingReachTheService() throws Exception {
        when(categoryService.listAllForAdmin(CategoryStatus.PRIVATE, 2, 5))
                .thenReturn(new PageResponse<>(List.of(), new PageResponse.PageMeta(5, 2, 0, 0)));

        mvc.perform(get("/api/v1/admin/categories")
                        .param("visibility", "PRIVATE").param("page", "2").param("size", "5")
                        .header(HttpHeaders.AUTHORIZATION, bearer("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.number").value(2));

        verify(categoryService).listAllForAdmin(CategoryStatus.PRIVATE, 2, 5);
    }

    @Test
    void anUnknownVisibilityFilterIsABadRequest() throws Exception {
        mvc.perform(get("/api/v1/admin/categories").param("visibility", "SECRET")
                        .header(HttpHeaders.AUTHORIZATION, bearer("ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verify(categoryService, never()).listAllForAdmin(any(), eq(0), eq(20));
    }

    @Test
    void thePublicCategoryListStillUsesThePublicOnlyServiceMethod() throws Exception {
        when(categoryService.listCategories()).thenReturn(List.of());

        mvc.perform(get("/api/v1/categories").header(HttpHeaders.AUTHORIZATION, bearer("USER")))
                .andExpect(status().isOk());

        verify(categoryService).listCategories();
    }

    // ---------------------------------------------------------------- expectedVersion contract

    @Test
    void patchingACourseWithoutExpectedVersionIsABadRequest() throws Exception {
        mvc.perform(patch("/api/v1/instructor/courses/{id}", courseId)
                        .header(HttpHeaders.AUTHORIZATION, bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"New title\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.expectedVersion").exists());

        verifyNoInteractions(courseService);
    }

    @Test
    void patchingACourseWithAWrongTypedExpectedVersionIsABadRequest() throws Exception {
        mvc.perform(patch("/api/v1/instructor/courses/{id}", courseId)
                        .header(HttpHeaders.AUTHORIZATION, bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"New title\",\"expectedVersion\":\"abc\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(courseService);
    }

    @Test
    void patchingACourseWithAnExpectedVersionPassesItToTheService() throws Exception {
        when(courseService.updateCourse(eq(userId), eq(courseId), any(UpdateCourseRequest.class)))
                .thenReturn(courseResponse(4));

        mvc.perform(patch("/api/v1/instructor/courses/{id}", courseId)
                        .header(HttpHeaders.AUTHORIZATION, bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"New title\",\"expectedVersion\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(4))
                .andExpect(jsonPath("$.hiddenByAdmin").value(false));

        org.mockito.ArgumentCaptor<UpdateCourseRequest> sent = org.mockito.ArgumentCaptor
                .forClass(UpdateCourseRequest.class);
        verify(courseService).updateCourse(eq(userId), eq(courseId), sent.capture());
        org.junit.jupiter.api.Assertions.assertEquals(3L, sent.getValue().expectedVersion());
    }

    @Test
    void changingVisibilityWithoutExpectedVersionIsABadRequest() throws Exception {
        mvc.perform(patch("/api/v1/instructor/courses/{id}/visibility", courseId)
                        .header(HttpHeaders.AUTHORIZATION, bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"visibility\":\"PUBLISHED\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.expectedVersion").exists());

        verifyNoInteractions(courseService);
    }

    @Test
    void changingVisibilityWithAWrongTypedExpectedVersionIsABadRequest() throws Exception {
        mvc.perform(patch("/api/v1/instructor/courses/{id}/visibility", courseId)
                        .header(HttpHeaders.AUTHORIZATION, bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"visibility\":\"PUBLISHED\",\"expectedVersion\":\"one\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(courseService);
    }

    @Test
    void changingVisibilityPassesTheExpectedVersionToTheService() throws Exception {
        when(courseService.changeVisibility(userId, courseId, CourseStatus.PUBLISHED, 9L))
                .thenReturn(courseResponse(10));

        mvc.perform(patch("/api/v1/instructor/courses/{id}/visibility", courseId)
                        .header(HttpHeaders.AUTHORIZATION, bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"visibility\":\"PUBLISHED\",\"expectedVersion\":9}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(10));
    }

    // ---------------------------------------------------------------- platform permissions (method security)

    @Test
    void aMethodSecurity403IsAProblemDetailsBodyWithAMachineReadableCode() throws Exception {
        mvc.perform(get("/api/v1/admin/categories").header(HttpHeaders.AUTHORIZATION, bearer("USER")))
                .andExpect(status().isForbidden())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/problem+json"))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Forbidden"))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
                // The failed expression is never echoed to the client.
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("category:manage"))));
    }

    @Test
    void aPlainUserCanCreateACourseAndListTheirOwn() throws Exception {
        when(courseService.createCourse(eq(userId), any())).thenReturn(courseResponse(0));
        when(courseService.listCourses(userId, null, null, 0, 20))
                .thenReturn(new PageResponse<>(List.of(), new PageResponse.PageMeta(20, 0, 0, 0)));

        mvc.perform(post("/api/v1/instructor/courses")
                        .header(HttpHeaders.AUTHORIZATION, bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Java\",\"level\":\"BEGINNER\",\"categoryId\":\""
                                + UUID.randomUUID() + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(courseId.toString()));
        mvc.perform(get("/api/v1/instructor/courses").header(HttpHeaders.AUTHORIZATION, bearer("USER")))
                .andExpect(status().isOk());
    }

    @Test
    void creatingACourseNeedsAToken() throws Exception {
        mvc.perform(post("/api/v1/instructor/courses").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Java\"}"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(courseService);
    }

    @Test
    void aPlainUserCannotCreateACategoryOrChangeItsVisibility() throws Exception {
        mvc.perform(post("/api/v1/categories/add")
                        .header(HttpHeaders.AUTHORIZATION, bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Music\",\"status\":\"PUBLIC\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        mvc.perform(patch("/api/v1/categories/{id}/visibility", UUID.randomUUID())
                        .header(HttpHeaders.AUTHORIZATION, bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"visibility\":\"PRIVATE\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        verifyNoInteractions(categoryService);
    }

    @Test
    void anAdministratorCanCreateACategoryAndChangeItsVisibility() throws Exception {
        UUID categoryId = UUID.randomUUID();
        CategoryResponse created = new CategoryResponse(categoryId, "Music", null, CategoryStatus.PUBLIC, "music",
                Instant.parse("2026-01-01T00:00:00Z"), userId);
        when(categoryService.createCategory(eq(userId), any(CreateCategoryRequest.class))).thenReturn(created);
        when(categoryService.changeCategoryVisibility(userId, categoryId, CategoryStatus.PRIVATE)).thenReturn(created);

        mvc.perform(post("/api/v1/categories/add")
                        .header(HttpHeaders.AUTHORIZATION, bearer("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Music\",\"status\":\"PUBLIC\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(categoryId.toString()));
        mvc.perform(patch("/api/v1/categories/{id}/visibility", categoryId)
                        .header(HttpHeaders.AUTHORIZATION, bearer("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"visibility\":\"PRIVATE\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void theCategoryWriteRoutesNeedAToken() throws Exception {
        mvc.perform(post("/api/v1/categories/add").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Music\",\"status\":\"PUBLIC\"}"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(categoryService);
    }

    // ---------------------------------------------------------------- content lock and lesson patch

    @Test
    void aLockedCourseAnswers409WithTheContentLockedCode() throws Exception {
        UUID sectionId = UUID.randomUUID();
        when(contentService.createSection(eq(userId), eq(courseId), any(CreateSectionRequest.class)))
                .thenThrow(CourseErrors.contentLocked());
        when(contentService.updateLesson(eq(userId), eq(courseId), eq(sectionId), any(UUID.class),
                any(UpdateLessonRequest.class))).thenThrow(CourseErrors.contentLocked());
        when(contentService.reorderSections(eq(userId), eq(courseId), any())).thenThrow(CourseErrors.contentLocked());

        mvc.perform(post("/api/v1/instructor/courses/{id}/sections", courseId)
                        .header(HttpHeaders.AUTHORIZATION, bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Chapter\"}"))
                .andExpect(status().isConflict())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/problem+json"))
                .andExpect(jsonPath("$.code").value("COURSE_CONTENT_LOCKED"))
                .andExpect(jsonPath("$.status").value(409));
        mvc.perform(patch("/api/v1/instructor/courses/{id}/sections/{s}/lessons/{l}", courseId, sectionId,
                        UUID.randomUUID())
                        .header(HttpHeaders.AUTHORIZATION, bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"New\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COURSE_CONTENT_LOCKED"));
        mvc.perform(put("/api/v1/instructor/courses/{id}/sections/order", courseId)
                        .header(HttpHeaders.AUTHORIZATION, bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[\"" + UUID.randomUUID() + "\"]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COURSE_CONTENT_LOCKED"));
    }

    @Test
    void aServiceLevel403KeepsItsOwnStableCode() throws Exception {
        when(contentService.listSections(userId, courseId)).thenThrow(CourseErrors.forbidden());

        mvc.perform(get("/api/v1/instructor/courses/{id}/sections", courseId)
                        .header(HttpHeaders.AUTHORIZATION, bearer("USER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COURSE_FORBIDDEN"));
    }

    @Test
    void thePatchLessonBodyReachesTheServiceWithUrlAndContentAndIgnoresAContentType() throws Exception {
        UUID sectionId = UUID.randomUUID();
        UUID lessonId = UUID.randomUUID();
        when(contentService.updateLesson(eq(userId), eq(courseId), eq(sectionId), eq(lessonId),
                any(UpdateLessonRequest.class)))
                .thenReturn(new SectionResponse.LessonResponse(lessonId, "T", null,
                        com.project.online_platform.course.entity.ContentType.VIDEO, "https://cdn.example.com/v.mp4",
                        null, 60, 1));

        mvc.perform(patch("/api/v1/instructor/courses/{id}/sections/{s}/lessons/{l}", courseId, sectionId, lessonId)
                        .header(HttpHeaders.AUTHORIZATION, bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contentUrl\":\"https://cdn.example.com/v.mp4\",\"content\":\"\","
                                + "\"durationSeconds\":60,\"contentType\":\"TEXT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contentType").value("VIDEO"));

        org.mockito.ArgumentCaptor<UpdateLessonRequest> sent = org.mockito.ArgumentCaptor
                .forClass(UpdateLessonRequest.class);
        verify(contentService).updateLesson(eq(userId), eq(courseId), eq(sectionId), eq(lessonId), sent.capture());
        org.junit.jupiter.api.Assertions.assertEquals("https://cdn.example.com/v.mp4", sent.getValue().contentUrl());
        // An empty string is passed through as is: the service turns it into "clear this field".
        org.junit.jupiter.api.Assertions.assertEquals("", sent.getValue().content());
        org.junit.jupiter.api.Assertions.assertEquals(60, sent.getValue().durationSeconds());
        org.junit.jupiter.api.Assertions.assertNull(sent.getValue().title());
    }

    @Test
    void anOversizedMaterialUrlIsABadRequestBeforeTheService() throws Exception {
        String url = urlOfLength(501);

        mvc.perform(patch("/api/v1/instructor/courses/{id}/sections/{s}/lessons/{l}", courseId, UUID.randomUUID(),
                        UUID.randomUUID())
                        .header(HttpHeaders.AUTHORIZATION, bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"contentUrl\":\"" + url + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.contentUrl").exists());

        verifyNoInteractions(contentService);
    }

    @Test
    void anOversizedMaterialUrlIsABadRequestWhenCreatingALessonToo() throws Exception {
        mvc.perform(post("/api/v1/instructor/courses/{id}/sections/{s}/lessons", courseId, UUID.randomUUID())
                        .header(HttpHeaders.AUTHORIZATION, bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Doc\",\"contentType\":\"DOCUMENT\",\"contentUrl\":\""
                                + urlOfLength(501) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.contentUrl").exists());

        verifyNoInteractions(contentService);
    }

    @Test
    void aMaterialUrlOfExactly500CharactersReachesTheService() throws Exception {
        UUID sectionId = UUID.randomUUID();
        UUID lessonId = UUID.randomUUID();
        String url = urlOfLength(500);
        SectionResponse.LessonResponse lesson = new SectionResponse.LessonResponse(lessonId, "Doc", null,
                com.project.online_platform.course.entity.ContentType.DOCUMENT, url, null, null, 1);
        when(contentService.updateLesson(eq(userId), eq(courseId), eq(sectionId), eq(lessonId),
                any(UpdateLessonRequest.class))).thenReturn(lesson);
        when(contentService.createLesson(eq(userId), eq(courseId), eq(sectionId),
                any(com.project.online_platform.course.dto.request.CreateLessonRequest.class))).thenReturn(lesson);

        mvc.perform(patch("/api/v1/instructor/courses/{id}/sections/{s}/lessons/{l}", courseId, sectionId, lessonId)
                        .header(HttpHeaders.AUTHORIZATION, bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"contentUrl\":\"" + url + "\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/instructor/courses/{id}/sections/{s}/lessons", courseId, sectionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Doc\",\"contentType\":\"DOCUMENT\",\"contentUrl\":\"" + url
                                + "\"}"))
                .andExpect(status().isCreated());
    }

    /** An https URL with exactly {@code length} characters (the column and the request limit are 500). */
    private static String urlOfLength(int length) {
        String prefix = "https://example.com/";
        return prefix + "a".repeat(length - prefix.length());
    }
}
