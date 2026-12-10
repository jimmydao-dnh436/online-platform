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

import com.project.online_platform.course.dto.request.UpdateCourseRequest;
import com.project.online_platform.course.dto.response.CategoryResponse;
import com.project.online_platform.course.dto.response.CourseResponse;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.entity.CourseLevel;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.service.CategoryService;
import com.project.online_platform.course.service.CourseService;
import com.project.online_platform.pkg.jwtutils.ClockConfig;
import com.project.online_platform.pkg.jwtutils.JwtConfig;
import com.project.online_platform.pkg.jwtutils.JwtUtils;
import com.project.online_platform.pkg.security.AccountSession;
import com.project.online_platform.pkg.security.AccountSessionLookup;
import com.project.online_platform.pkg.security.SecurityConfig;
import com.project.online_platform.shared.security.CurrentUserProvider;
import com.project.online_platform.shared.security.rbac.JwtPermissionAuthoritiesConverter;
import com.project.online_platform.shared.security.rbac.RbacTestPolicies;

/**
 * HTTP contract of the category and instructor-course controllers behind the real security filter chain and real
 * JWT verification (same set-up as {@code SecurityConfigTest}); the services are mocks, so no database is used.
 * Go equivalent: {@code httptest} requests through the real middleware stack into the handlers, with the use-case
 * layer replaced by fakes.
 */
@WebMvcTest(controllers = { CategoryController.class, AdminCategoryController.class,
        InstructorCourseController.class })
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
                .andExpect(jsonPath("$.code").value("ADMIN_ONLY"));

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
}
