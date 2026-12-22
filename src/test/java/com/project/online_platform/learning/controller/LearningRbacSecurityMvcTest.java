package com.project.online_platform.learning.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.project.online_platform.learning.EnrolmentStatus;
import com.project.online_platform.learning.dto.response.EnrolmentResponse;
import com.project.online_platform.learning.dto.response.LearnerProgressItem;
import com.project.online_platform.learning.exception.LearningErrors;
import com.project.online_platform.learning.service.CourseLearnersService;
import com.project.online_platform.learning.service.EnrolmentService;
import com.project.online_platform.shared.config.ClockConfig;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.shared.security.AccountSession;
import com.project.online_platform.shared.security.AccountSessionLookup;
import com.project.online_platform.shared.security.CurrentUserProvider;
import com.project.online_platform.shared.security.SecurityConfig;
import com.project.online_platform.shared.security.jwt.JwtConfig;
import com.project.online_platform.shared.security.jwt.JwtUtils;
import com.project.online_platform.shared.security.rbac.AccessPolicy;
import com.project.online_platform.shared.security.rbac.JwtPermissionAuthoritiesConverter;
import com.project.online_platform.shared.security.rbac.Permission;
import com.project.online_platform.shared.security.rbac.RbacTables;
import com.project.online_platform.shared.security.rbac.RbacTestPolicies;
import com.project.online_platform.shared.security.rbac.RoleCode;
import com.project.online_platform.shared.security.rbac.RolePermissionRegistry;

/**
 * Learning permissions at the HTTP edge: the real security filter chain, real JWT verification and the real
 * method-security interceptor, with the Learning services replaced by mocks (no database).
 * <p>
 * Enrol and leave carry {@code @PreAuthorize("hasAuthority('enrolment:self')")}; the learners list has no URL rule
 * of its own, so the controller must reach the service (which owns the course-team decision) for any signed-in user.
 * Go equivalent: {@code httptest} through the real auth middleware into the handlers, with the use cases faked.
 */
@WebMvcTest(controllers = { EnrolmentController.class, CourseLearnersController.class })
@Import({ SecurityConfig.class, JwtConfig.class, ClockConfig.class, JwtUtils.class, CurrentUserProvider.class })
@TestPropertySource(properties = {
        // Fixed test-only key (32 bytes of Base64); never used outside tests.
        "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.jwt.issuer=online-platform",
        "app.jwt.access-token-ttl=15m",
        "app.jwt.refresh-token-ttl=7d" })
class LearningRbacSecurityMvcTest {

    /**
     * A policy whose answer for the platform roles can be swapped per test. Only {@code permissionsOf} matters in
     * this slice (the JWT converter calls it); it lets one test play "a migration removed enrolment:self from
     * ACCOUNT" without a second Spring context.
     */
    static class SwitchablePolicy extends AccessPolicy {

        private final AccessPolicy defaults = RbacTestPolicies.seededPolicy();
        private volatile AccessPolicy active = defaults;

        SwitchablePolicy() {
            super(RolePermissionRegistry.fromTables(RbacTestPolicies.seededTables()));
        }

        void useDefaults() {
            active = defaults;
        }

        void revokeEnrolmentSelf() {
            RbacTables seed = RbacTestPolicies.seededTables();
            List<RbacTables.Grant> grants = seed.grants().stream()
                    .filter(g -> !g.permissionCode().equals(Permission.ENROLMENT_SELF.code())).toList();
            active = new AccessPolicy(RolePermissionRegistry.fromTables(
                    new RbacTables(seed.roles(), seed.permissions(), grants)));
        }

        @Override
        public Set<Permission> permissionsOf(Collection<RoleCode> roles) {
            return active.permissionsOf(roles);
        }
    }

    /** The web slice has no user module and no RBAC tables: the default matrix is supplied directly. */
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
        SwitchablePolicy accessPolicy() {
            return new SwitchablePolicy();
        }

        @Bean
        JwtPermissionAuthoritiesConverter jwtPermissionAuthoritiesConverter(SwitchablePolicy policy) {
            return new JwtPermissionAuthoritiesConverter(policy);
        }
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    private SwitchablePolicy policy;

    @MockitoBean
    private AccountSessionLookup sessions;
    @MockitoBean
    private EnrolmentService enrolmentService;
    @MockitoBean
    private CourseLearnersService learnersService;

    private final UUID userId = UUID.randomUUID();
    private final UUID courseId = UUID.randomUUID();
    private static final String ENROLMENT = "/api/v1/learning/courses/{c}/enrolment";
    private static final String LEARNERS = "/api/v1/learning/courses/{c}/learners";

    @BeforeEach
    void setUp() {
        policy.useDefaults();
        when(sessions.find(any(UUID.class))).thenReturn(Optional.of(new AccountSession(false, 0)));
    }

    private String bearer(String role) {
        return "Bearer " + jwtUtils.generateAccessToken(userId, "someone@example.com", List.of(role), 0);
    }

    private EnrolmentResponse enrolmentResponse() {
        return new EnrolmentResponse(UUID.randomUUID(), courseId, EnrolmentStatus.ACTIVE, 0, 0, 4,
                Instant.parse("2026-01-01T00:00:00Z"), null, null, null);
    }

    // ---------------------------------------------------------------- enrol and leave: enrolment:self

    @Test
    void aSignedInUserEnrolsAndTheServiceIsCalledWithTheTokenSubject() throws Exception {
        when(enrolmentService.enrol(userId, false, courseId))
                .thenReturn(new EnrolmentService.EnrolResult(enrolmentResponse(), true));

        mvc.perform(post(ENROLMENT, courseId).header(HttpHeaders.AUTHORIZATION, bearer("USER")))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "/api/v1/learning/courses/" + courseId + "/enrolment"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        verify(enrolmentService).enrol(userId, false, courseId);
    }

    @Test
    void aReturningLearnerGets200InsteadOf201() throws Exception {
        when(enrolmentService.enrol(userId, false, courseId))
                .thenReturn(new EnrolmentService.EnrolResult(enrolmentResponse(), false));

        mvc.perform(post(ENROLMENT, courseId).header(HttpHeaders.AUTHORIZATION, bearer("USER")))
                .andExpect(status().isOk());
    }

    @Test
    void aSignedInUserLeavesTheCourse() throws Exception {
        mvc.perform(delete(ENROLMENT, courseId).header(HttpHeaders.AUTHORIZATION, bearer("USER")))
                .andExpect(status().isNoContent());

        verify(enrolmentService).leave(userId, courseId);
    }

    @Test
    void enrolAndLeaveNeedAToken() throws Exception {
        mvc.perform(post(ENROLMENT, courseId)).andExpect(status().isUnauthorized());
        mvc.perform(delete(ENROLMENT, courseId)).andExpect(status().isUnauthorized());

        verifyNoInteractions(enrolmentService);
    }

    @Test
    void enrolAndLeaveAreRefusedWithProblemDetailsOnceTheMatrixRevokesEnrolmentSelf() throws Exception {
        policy.revokeEnrolmentSelf();

        mvc.perform(post(ENROLMENT, courseId).header(HttpHeaders.AUTHORIZATION, bearer("USER")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        mvc.perform(delete(ENROLMENT, courseId).header(HttpHeaders.AUTHORIZATION, bearer("USER")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        // The interceptor stopped both calls before the controller body ran.
        verifyNoInteractions(enrolmentService);
    }

    @Test
    void myEnrolmentAndMyCoursesStayOpenToAnySignedInUserEvenWithoutEnrolmentSelf() throws Exception {
        // They only return the caller's own data, so they are deliberately not behind enrolment:self.
        policy.revokeEnrolmentSelf();
        when(enrolmentService.get(userId, courseId)).thenReturn(enrolmentResponse());
        when(enrolmentService.myCourses(eq(userId), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        mvc.perform(get(ENROLMENT, courseId).header(HttpHeaders.AUTHORIZATION, bearer("USER")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/learning/my-courses").header(HttpHeaders.AUTHORIZATION, bearer("USER")))
                .andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- learners list: decided in the service

    @Test
    void theLearnersListNeedsAToken() throws Exception {
        mvc.perform(get(LEARNERS, courseId)).andExpect(status().isUnauthorized());

        verifyNoInteractions(learnersService);
    }

    @Test
    void theControllerPassesTheCallerAndTheFiltersToTheServiceWhichAllowsIt() throws Exception {
        LearnerProgressItem item = new LearnerProgressItem(UUID.randomUUID(), "Learner", EnrolmentStatus.ACTIVE, 50,
                2, 4, Instant.parse("2026-01-01T00:00:00Z"), null, null);
        Pageable page = PageRequest.of(0, 20);
        when(learnersService.learners(eq(userId), eq(courseId), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(item), page, 1));

        mvc.perform(get(LEARNERS, courseId).header(HttpHeaders.AUTHORIZATION, bearer("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].learnerName").value("Learner"))
                .andExpect(jsonPath("$.content[0].progressPercent").value(50));

        verify(learnersService).learners(eq(userId), eq(courseId), isNull(), any(Pageable.class));
    }

    @Test
    void aRefusalFromTheServiceReachesTheClientAs403WithItsStableCode() throws Exception {
        when(learnersService.learners(eq(userId), eq(courseId), any(), any(Pageable.class)))
                .thenThrow(LearningErrors.notCourseTeam());

        mvc.perform(get(LEARNERS, courseId).header(HttpHeaders.AUTHORIZATION, bearer("USER")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("NOT_COURSE_TEAM"));
    }
}
