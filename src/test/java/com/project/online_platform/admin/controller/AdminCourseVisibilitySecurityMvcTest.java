package com.project.online_platform.admin.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

import com.project.online_platform.admin.service.AuditLogService;
import com.project.online_platform.admin.service.CourseModerationService;
import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.course.VisibilityChange;
import com.project.online_platform.course.exception.CourseErrors;
import com.project.online_platform.shared.config.ClockConfig;
import com.project.online_platform.shared.security.AccountSession;
import com.project.online_platform.shared.security.AccountSessionLookup;
import com.project.online_platform.shared.security.CurrentUserProvider;
import com.project.online_platform.shared.security.SecurityConfig;
import com.project.online_platform.shared.security.jwt.JwtConfig;
import com.project.online_platform.shared.security.jwt.JwtUtils;
import com.project.online_platform.shared.security.rbac.AccessPolicy;
import com.project.online_platform.shared.security.rbac.JwtPermissionAuthoritiesConverter;
import com.project.online_platform.shared.security.rbac.RbacTestPolicies;

/**
 * {@code PATCH /api/v1/admin/courses/{id}/visibility} through the real security chain and the real
 * {@link CourseModerationService}: the route is guarded by the permission {@code course:moderate} (which the default
 * matrix grants to ADMIN), a plain USER is refused with the Problem Details body {@code ACCESS_DENIED}, and an error
 * thrown by the Course module is mapped by the shared handler with its own {@code code}. Only the Course API and the
 * audit log are mocks, so no database is needed.
 */
@WebMvcTest(controllers = AdminCourseModerationController.class)
@Import({ SecurityConfig.class, JwtConfig.class, ClockConfig.class, JwtUtils.class, CurrentUserProvider.class,
        CourseModerationService.class })
@TestPropertySource(properties = {
        // Fixed test-only key (32 bytes of Base64); never used outside tests.
        "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.jwt.issuer=online-platform",
        "app.jwt.access-token-ttl=15m",
        "app.jwt.refresh-token-ttl=7d" })
class AdminCourseVisibilitySecurityMvcTest {

    /** The web slice has no user module and no RBAC tables: the default permission matrix is supplied directly. */
    @TestConfiguration
    static class RbacConfig {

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
        AccessPolicy accessPolicy() {
            return RbacTestPolicies.seededPolicy();
        }

        @Bean
        JwtPermissionAuthoritiesConverter jwtPermissionAuthoritiesConverter(AccessPolicy policy) {
            return new JwtPermissionAuthoritiesConverter(policy);
        }
    }

    private static final String BODY = "{\"visibility\":\"HIDDEN\",\"reason\":\"copyright\"}";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JwtUtils jwtUtils;

    @MockitoBean
    private AccountSessionLookup sessions;
    @MockitoBean
    private CourseApi courseApi;
    @MockitoBean
    private AuditLogService auditLog;

    private final UUID adminId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID courseId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(sessions.find(any(UUID.class))).thenReturn(Optional.of(new AccountSession(false, 0)));
    }

    private String bearer(UUID id, String role) {
        return "Bearer " + jwtUtils.generateAccessToken(id, "someone@example.test", List.of(role), 0);
    }

    private org.springframework.test.web.servlet.ResultActions patchVisibility(String token, String body)
            throws Exception {
        return mvc.perform(patch("/api/v1/admin/courses/{id}/visibility", courseId)
                .header(HttpHeaders.AUTHORIZATION, token).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void anOrdinaryUserIsRefusedWithAccessDeniedAndNothingIsChanged() throws Exception {
        patchVisibility(bearer(userId, "USER"), BODY)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        verifyNoInteractions(courseApi, auditLog);
    }

    @Test
    void withoutATokenTheRouteIsUnauthorized() throws Exception {
        mvc.perform(patch("/api/v1/admin/courses/{id}/visibility", courseId)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(courseApi, auditLog);
    }

    @Test
    void anAdministratorGetsThroughAndTheChangeIsAudited() throws Exception {
        CourseRef hidden = new CourseRef(courseId, "Java", "HIDDEN", UUID.randomUUID(), null, null);
        when(courseApi.changeVisibilityByAdmin(courseId, "HIDDEN")).thenReturn(new VisibilityChange(hidden, true, "PUBLISHED"));

        patchVisibility(bearer(adminId, "ADMIN"), BODY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(courseId.toString()))
                .andExpect(jsonPath("$.status").value("HIDDEN"));

        verify(auditLog).record(any(), org.mockito.ArgumentMatchers.eq("COURSE_HIDDEN"),
                org.mockito.ArgumentMatchers.eq("COURSE"), org.mockito.ArgumentMatchers.eq(courseId),
                org.mockito.ArgumentMatchers.eq("copyright"), any());
    }

    @Test
    void aRepeatedRequestIsOkButIsNotAuditedAgain() throws Exception {
        CourseRef hidden = new CourseRef(courseId, "Java", "HIDDEN", UUID.randomUUID(), null, null);
        when(courseApi.changeVisibilityByAdmin(courseId, "HIDDEN")).thenReturn(new VisibilityChange(hidden, false, "HIDDEN"));

        patchVisibility(bearer(adminId, "ADMIN"), BODY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("HIDDEN"));

        verify(auditLog, never()).record(any(), any(), any(), any(), any(), any());
    }

    @Test
    void anErrorOfTheCourseModuleReachesTheClientWithItsOwnCode() throws Exception {
        when(courseApi.changeVisibilityByAdmin(courseId, "PUBLISHED")).thenThrow(CourseErrors.notHiddenByAdmin());

        patchVisibility(bearer(adminId, "ADMIN"), "{\"visibility\":\"PUBLISHED\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COURSE_NOT_HIDDEN_BY_ADMIN"));

        verify(auditLog, never()).record(any(), any(), any(), any(), any(), any());
    }

    @Test
    void aDraftHideIsAConflictNotAServerError() throws Exception {
        when(courseApi.changeVisibilityByAdmin(courseId, "HIDDEN"))
                .thenThrow(CourseErrors.invalidVisibility("DRAFT", "HIDDEN"));

        patchVisibility(bearer(adminId, "ADMIN"), BODY)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_VISIBILITY_CHANGE"));
    }
}
