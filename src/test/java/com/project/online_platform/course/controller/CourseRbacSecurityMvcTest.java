package com.project.online_platform.course.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

import com.project.online_platform.course.CourseEnrolmentCheck;
import com.project.online_platform.course.entity.CategoryEntity;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.entity.CourseTeamMember;
import com.project.online_platform.course.mapper.CourseMapper;
import com.project.online_platform.course.repository.CategoryRepository;
import com.project.online_platform.course.repository.CourseRepository;
import com.project.online_platform.course.repository.CourseTeamMemberRepository;
import com.project.online_platform.course.repository.LessonRepository;
import com.project.online_platform.course.repository.SectionRepository;
import com.project.online_platform.course.service.CourseAccess;
import com.project.online_platform.course.service.CourseContentService;
import com.project.online_platform.course.service.CoursePublishPolicy;
import com.project.online_platform.course.service.CourseService;
import com.project.online_platform.course.service.CourseTeamService;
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
import com.project.online_platform.user.UserApi;

/**
 * Course permissions end to end, below the controllers: the real security filter chain, real JWT verification, the
 * real {@code CourseContentService}, {@code CourseTeamService}, {@code CourseService} and {@code CourseAccess}, and
 * the real permission matrix. Only the repositories (and the User module's {@code UserApi}) are mocks, so no
 * database is needed.
 * <p>
 * It proves what a service-level mock cannot: that an owner is let in, and that a teaching assistant, who holds a
 * course role but none of the course permissions, is refused with 403 {@code COURSE_FORBIDDEN} on every
 * content, metadata, visibility and team route. Go equivalent: {@code httptest} through the real middleware stack
 * and use cases, with the repositories replaced by fakes.
 */
@WebMvcTest(controllers = { InstructorContentController.class, InstructorCourseController.class,
        CourseTeamController.class })
@Import({ SecurityConfig.class, JwtConfig.class, ClockConfig.class, JwtUtils.class, CurrentUserProvider.class,
        CourseAccess.class, CourseContentService.class, CourseTeamService.class, CourseService.class,
        CoursePublishPolicy.class, CourseMapper.class })
@TestPropertySource(properties = {
        // Fixed test-only key (32 bytes of Base64); never used outside tests.
        "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.jwt.issuer=online-platform",
        "app.jwt.access-token-ttl=15m",
        "app.jwt.refresh-token-ttl=7d" })
class CourseRbacSecurityMvcTest {

    /** The web slice has no user module and no RBAC database tables: the default matrix is supplied directly. */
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

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JwtUtils jwtUtils;

    @MockitoBean
    private AccountSessionLookup sessions;
    @MockitoBean
    private CourseRepository courses;
    @MockitoBean
    private CategoryRepository categories;
    @MockitoBean
    private CourseTeamMemberRepository teamMembers;
    @MockitoBean
    private CourseEnrolmentCheck enrolmentCheck;
    @MockitoBean
    private SectionRepository sections;
    @MockitoBean
    private LessonRepository lessons;
    @MockitoBean
    private UserApi userApi;

    private final UUID owner = UUID.randomUUID();
    private final UUID assistant = UUID.randomUUID();
    private final UUID stranger = UUID.randomUUID();
    private final UUID courseId = UUID.randomUUID();
    private final UUID sectionId = UUID.randomUUID();
    private final UUID lessonId = UUID.randomUUID();
    private final Course course = new Course();

    @BeforeEach
    void setUp() {
        when(sessions.find(any(UUID.class))).thenReturn(Optional.of(new AccountSession(false, 0)));

        CategoryEntity category = new CategoryEntity();
        category.setId(UUID.randomUUID());
        course.setId(courseId);
        course.setInstructorId(owner);
        course.setCategory(category);
        course.setStatus(CourseStatus.DRAFT);
        when(courses.findById(courseId)).thenReturn(Optional.of(course));
        when(courses.findByIdForUpdate(courseId)).thenReturn(Optional.of(course));
        // The assistant is a real team member (with grading on, which still grants no course permission).
        when(teamMembers.findByCourseIdAndUserId(courseId, assistant))
                .thenReturn(Optional.of(new CourseTeamMember(courseId, assistant, true, owner)));
    }

    private String bearer(UUID userId) {
        return "Bearer " + jwtUtils.generateAccessToken(userId, "someone@example.com", List.of("USER"), 0);
    }

    private static final String SECTIONS = "/api/v1/instructor/courses/{c}/sections";

    // ---------------------------------------------------------------- a teaching assistant edits nothing

    @Test
    void aTeachingAssistantCannotChangeChaptersOrLessons() throws Exception {
        String token = bearer(assistant);

        mvc.perform(post(SECTIONS, courseId).header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Chapter\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("COURSE_FORBIDDEN"));
        mvc.perform(patch(SECTIONS + "/{s}", courseId, sectionId).header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"New\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("COURSE_FORBIDDEN"));
        mvc.perform(delete(SECTIONS + "/{s}", courseId, sectionId).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("COURSE_FORBIDDEN"));
        mvc.perform(put(SECTIONS + "/order", courseId).header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[\"" + sectionId + "\"]}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("COURSE_FORBIDDEN"));
        mvc.perform(post(SECTIONS + "/{s}/lessons", courseId, sectionId).header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"L\",\"contentType\":\"TEXT\",\"content\":\"body\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("COURSE_FORBIDDEN"));
        mvc.perform(patch(SECTIONS + "/{s}/lessons/{l}", courseId, sectionId, lessonId)
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"New\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("COURSE_FORBIDDEN"));
        mvc.perform(delete(SECTIONS + "/{s}/lessons/{l}", courseId, sectionId, lessonId)
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("COURSE_FORBIDDEN"));
        mvc.perform(put(SECTIONS + "/{s}/lessons/order", courseId, sectionId)
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[\"" + lessonId + "\"]}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("COURSE_FORBIDDEN"));

        // Refused before anything was read from or written to the content tables.
        verifyNoInteractions(sections, lessons);
    }

    @Test
    void aTeachingAssistantReadsTheContentAndAStrangerDoesNot() throws Exception {
        mvc.perform(get(SECTIONS, courseId).header(HttpHeaders.AUTHORIZATION, bearer(assistant)))
                .andExpect(status().isOk());
        mvc.perform(get(SECTIONS, courseId).header(HttpHeaders.AUTHORIZATION, bearer(stranger)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("COURSE_FORBIDDEN"));
    }

    @Test
    void aTeachingAssistantAndAStrangerCannotEditTheCourseOrChangeItsVisibility() throws Exception {
        for (UUID user : List.of(assistant, stranger)) {
            String token = bearer(user);

            mvc.perform(get("/api/v1/instructor/courses/{c}", courseId).header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("COURSE_FORBIDDEN"));
            mvc.perform(patch("/api/v1/instructor/courses/{c}", courseId).header(HttpHeaders.AUTHORIZATION, token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"New\",\"expectedVersion\":0}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("COURSE_FORBIDDEN"));
            mvc.perform(patch("/api/v1/instructor/courses/{c}/visibility", courseId)
                            .header(HttpHeaders.AUTHORIZATION, token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"visibility\":\"PUBLISHED\",\"expectedVersion\":0}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("COURSE_FORBIDDEN"));
        }
        verify(courses, never()).saveAndFlush(any());
    }

    @Test
    void aTeachingAssistantAndAStrangerCannotManageTheTeam() throws Exception {
        for (UUID user : List.of(assistant, stranger)) {
            String token = bearer(user);

            mvc.perform(get("/api/v1/instructor/courses/{c}/team", courseId)
                            .header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("COURSE_FORBIDDEN"));
            mvc.perform(post("/api/v1/instructor/courses/{c}/team", courseId)
                            .header(HttpHeaders.AUTHORIZATION, token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"userId\":\"" + UUID.randomUUID() + "\"}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("COURSE_FORBIDDEN"));
            mvc.perform(delete("/api/v1/instructor/courses/{c}/team/{u}", courseId, assistant)
                            .header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("COURSE_FORBIDDEN"));
        }
        verify(teamMembers, never()).saveAndFlush(any());
        verifyNoInteractions(userApi);
    }

    // ---------------------------------------------------------------- the owner is let in, then the DRAFT rule applies

    @Test
    void theOwnerAddsAChapterToADraftCourse() throws Exception {
        when(sections.findMaxPosition(courseId)).thenReturn(0);
        when(sections.save(any())).thenAnswer(inv -> inv.getArgument(0));

        mvc.perform(post(SECTIONS, courseId).header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Chapter\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Chapter"))
                .andExpect(jsonPath("$.position").value(1));
    }

    @Test
    void theOwnerGets409OnceTheCourseIsPublishedOrHidden() throws Exception {
        for (CourseStatus locked : List.of(CourseStatus.PUBLISHED, CourseStatus.HIDDEN)) {
            course.setStatus(locked);

            mvc.perform(post(SECTIONS, courseId).header(HttpHeaders.AUTHORIZATION, bearer(owner))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Chapter\"}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("COURSE_CONTENT_LOCKED"));
            mvc.perform(patch(SECTIONS + "/{s}/lessons/{l}", courseId, sectionId, lessonId)
                            .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"New\"}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("COURSE_CONTENT_LOCKED"));
        }
        verifyNoInteractions(sections, lessons);
    }

    @Test
    void theOwnerGetsAStableCodeWhenTheTeamMemberIsNotAnActiveAccount() throws Exception {
        UUID target = UUID.randomUUID();
        when(userApi.isActive(target)).thenReturn(false);

        mvc.perform(post("/api/v1/instructor/courses/{c}/team", courseId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":\"" + target + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TEAM_USER_NOT_AVAILABLE"))
                .andExpect(jsonPath("$.errors.userId").exists());

        verify(teamMembers, never()).saveAndFlush(any());
    }
}
