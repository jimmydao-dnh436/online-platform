package com.project.online_platform.shared.security.rbac;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.Page;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Controller;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import com.jayway.jsonpath.JsonPath;
import com.project.online_platform.accessibility.controller.PreferenceController;
import com.project.online_platform.accessibility.service.PreferenceService;
import com.project.online_platform.admin.controller.AdminAuditLogController;
import com.project.online_platform.admin.controller.AdminContentReportController;
import com.project.online_platform.admin.controller.AdminCourseModerationController;
import com.project.online_platform.admin.controller.AdminStatisticsController;
import com.project.online_platform.admin.controller.AdminUserController;
import com.project.online_platform.admin.service.AdminStatisticsService;
import com.project.online_platform.admin.service.AuditLogService;
import com.project.online_platform.admin.service.CourseModerationService;
import com.project.online_platform.admin.service.ReportModerationService;
import com.project.online_platform.admin.service.UserAdministrationService;
import com.project.online_platform.assessment.controller.AssessmentAuthoringController;
import com.project.online_platform.assessment.controller.AssessmentExecutionController;
import com.project.online_platform.assessment.model.AssessmentAttemptEntity;
import com.project.online_platform.assessment.model.AssessmentEntity;
import com.project.online_platform.assessment.model.AssessmentMode;
import com.project.online_platform.assessment.model.AssessmentStatus;
import com.project.online_platform.assessment.model.AttemptStatus;
import com.project.online_platform.assessment.repository.AssessmentAttemptRepository;
import com.project.online_platform.assessment.repository.AssessmentQuestionRepository;
import com.project.online_platform.assessment.repository.AssessmentRepository;
import com.project.online_platform.assessment.repository.AttemptAnswerRepository;
import com.project.online_platform.assessment.service.AssessmentAccess;
import com.project.online_platform.assessment.service.AssessmentApiAdapter;
import com.project.online_platform.assessment.service.AssessmentAuthoringService;
import com.project.online_platform.assessment.service.AssessmentDraftEditingService;
import com.project.online_platform.assessment.service.AssessmentExecutionService;
import com.project.online_platform.assessment.service.AttemptDeadlinePolicy;
import com.project.online_platform.assessment.service.AttemptDraftService;
import com.project.online_platform.assessment.service.AttemptHistoryService;
import com.project.online_platform.assessment.service.AttemptScorer;
import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.course.CourseEnrolmentCheck;
import com.project.online_platform.course.controller.AdminCategoryController;
import com.project.online_platform.course.controller.AssistedCourseController;
import com.project.online_platform.course.controller.CatalogController;
import com.project.online_platform.course.controller.CategoryController;
import com.project.online_platform.course.controller.CourseTeamController;
import com.project.online_platform.course.controller.InstructorContentController;
import com.project.online_platform.course.controller.InstructorCourseController;
import com.project.online_platform.course.entity.CategoryEntity;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.entity.ContentType;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.entity.CourseTeamMember;
import com.project.online_platform.course.entity.Lesson;
import com.project.online_platform.course.entity.Section;
import com.project.online_platform.course.mapper.CourseMapper;
import com.project.online_platform.course.repository.CategoryRepository;
import com.project.online_platform.course.repository.CourseRepository;
import com.project.online_platform.course.repository.CourseTeamMemberRepository;
import com.project.online_platform.course.repository.LessonRepository;
import com.project.online_platform.course.repository.SectionRepository;
import com.project.online_platform.course.service.AssistedCourseService;
import com.project.online_platform.course.service.CatalogService;
import com.project.online_platform.course.service.CategoryService;
import com.project.online_platform.course.service.CourseAccess;
import com.project.online_platform.course.service.CourseContentService;
import com.project.online_platform.course.service.CoursePublishPolicy;
import com.project.online_platform.course.service.CourseService;
import com.project.online_platform.course.service.CourseTeamService;
import com.project.online_platform.interaction.controller.CommentController;
import com.project.online_platform.interaction.controller.CourseAnnouncementController;
import com.project.online_platform.interaction.controller.DeadlineReminderController;
import com.project.online_platform.interaction.controller.DiscussionController;
import com.project.online_platform.interaction.controller.InstructorAnnouncementController;
import com.project.online_platform.interaction.controller.NotificationController;
import com.project.online_platform.interaction.controller.NotificationPreferenceController;
import com.project.online_platform.interaction.service.AnnouncementService;
import com.project.online_platform.interaction.service.DeadlineReminderService;
import com.project.online_platform.interaction.service.DiscussionService;
import com.project.online_platform.interaction.service.NotificationPreferenceService;
import com.project.online_platform.interaction.service.NotificationService;
import com.project.online_platform.interaction.service.ReportService;
import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.learning.controller.CourseLearnersController;
import com.project.online_platform.learning.controller.EnrolmentController;
import com.project.online_platform.learning.controller.StudyController;
import com.project.online_platform.learning.controller.SyncController;
import com.project.online_platform.learning.service.CourseLearnersService;
import com.project.online_platform.learning.service.EnrolmentService;
import com.project.online_platform.learning.service.OfflineSyncService;
import com.project.online_platform.learning.service.StudyService;
import com.project.online_platform.offline.controller.OfflineSyncController;
import com.project.online_platform.offline.service.OfflineGuardService;
import com.project.online_platform.shared.config.ClockConfig;
import com.project.online_platform.shared.security.AccountSession;
import com.project.online_platform.shared.security.AccountSessionLookup;
import com.project.online_platform.shared.security.CurrentUserProvider;
import com.project.online_platform.shared.security.SecurityConfig;
import com.project.online_platform.shared.security.jwt.JwtConfig;
import com.project.online_platform.shared.security.jwt.JwtUtils;
import com.project.online_platform.user.UserApi;

/**
 * Permission matrix of the HTTP API: for every endpoint of the Course, Learning, Assessment, Offline, Accessibility,
 * Interaction and Administration controllers, which caller gets 401, 403 or is let through. Go equivalent: one
 * table-driven {@code httptest} test over the real router and auth middleware.
 * <p>
 * <b>What is real and what is a mock.</b> The security filter chain, JWT verification, method security, the shared
 * error handler and the permission matrix are real. The services that decide per-course permissions are real where
 * their collaborators are only repositories or other modules' APIs, so the table proves their decisions:
 * the Assessment services, the Offline guard (with the Assessment API adapter) and the Course authoring services.
 * The Learning, Interaction, Administration, Catalog, Category and Accessibility services are mocks, so for them this
 * test proves only what the HTTP layer decides (401 without a token, {@code @PreAuthorize} and the controller's admin
 * check). A row that depends on such a service says so in its {@code basis} (layer {@link Layer#SERVICE_MOCKED}) and
 * names the test that covers that service; it must not be read as proof of the service rule.
 * <p>
 * <b>Completeness.</b> {@link #everyEndpointIsDeclaredInTheMatrix()} reads the handler mappings of the seven modules and
 * fails when a handler mapping of this slice has no row (and when a row names an endpoint that no longer exists).
 * {@link #everyControllerOfTheCoveredModulesIsRegisteredInThisSlice()} scans the classpath and fails when a controller
 * of those modules is missing from the {@code @WebMvcTest} list, because an unregistered controller has no handler
 * mapping and would escape the first check. Together they guarantee that nobody can add a controller or an endpoint to
 * the covered modules without stating here who may call it. The {@code user} module (login, register, password reset)
 * is deliberately outside this matrix: its routes are public or self-service and have their own tests.
 * <p>
 * "Allowed" means the request got past authentication and authorization and the controller answered normally: a 2xx
 * or a deliberate business 4xx. A 404, a 409, a 5xx or an exception escaping the controller is NOT "allowed"; a row
 * that really needs one of them must declare it ({@link Result#NOT_FOUND}, {@link Result#CONFLICT}), so a broken
 * fixture cannot pass silently. A 400 {@code VALIDATION_ERROR} is reported as {@link Result#BODY_REJECTED} because
 * the body is bound before authorization would hide the result. The one exception is {@link Result#AUTHENTICATED_ONLY},
 * used for rows whose decision lives in a mocked service: it only proves 401 without a token and that a signed-in
 * caller reaches the controller, so an empty answer of the mock (404, 500, exception) is accepted there.
 */
@WebMvcTest(controllers = {
        AdminCategoryController.class, CatalogController.class, CategoryController.class, CourseTeamController.class,
        InstructorContentController.class, InstructorCourseController.class, AssistedCourseController.class,
        CourseLearnersController.class, EnrolmentController.class, StudyController.class, SyncController.class,
        AssessmentAuthoringController.class, AssessmentExecutionController.class,
        OfflineSyncController.class, PreferenceController.class,
        CommentController.class, CourseAnnouncementController.class, DeadlineReminderController.class,
        DiscussionController.class, InstructorAnnouncementController.class, NotificationController.class,
        NotificationPreferenceController.class,
        AdminAuditLogController.class, AdminContentReportController.class, AdminCourseModerationController.class,
        AdminStatisticsController.class, AdminUserController.class })
@Import({ SecurityConfig.class, JwtConfig.class, ClockConfig.class, JwtUtils.class, CurrentUserProvider.class,
        // Real Course authoring services (repositories are mocks).
        CourseAccess.class, CourseContentService.class, CourseTeamService.class, CourseService.class,
        CoursePublishPolicy.class, CourseMapper.class, AssistedCourseService.class,
        // Real Assessment and Offline services (repositories and the Course/Learning/User APIs are mocks).
        AssessmentAuthoringService.class, AssessmentExecutionService.class, AssessmentApiAdapter.class,
        AssessmentAccess.class, AssessmentDraftEditingService.class, AttemptDraftService.class, AttemptScorer.class, AttemptDeadlinePolicy.class,
        AttemptHistoryService.class,
        OfflineGuardService.class })
@TestPropertySource(properties = {
        // Fixed test-only key (32 bytes of Base64); never used outside tests.
        "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.jwt.issuer=online-platform",
        "app.jwt.access-token-ttl=15m",
        "app.jwt.refresh-token-ttl=7d" })
class ApiPermissionMatrixMvcTest {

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
        AccessPolicy accessPolicy() {
            return RbacTestPolicies.seededPolicy();
        }

        @Bean
        JwtPermissionAuthoritiesConverter jwtPermissionAuthoritiesConverter(AccessPolicy policy) {
            return new JwtPermissionAuthoritiesConverter(policy);
        }
    }

    // ------------------------------------------------------------------ the callers

    /** Who sends the request. All but GUEST carry a real signed token; ADMIN is the only platform administrator. */
    enum Caller {
        /** No token. */
        GUEST,
        /** Signed in, no relation to the course. */
        USER,
        /** Enrolled in the course. */
        STUDENT,
        /** Teaching assistant of the course without the grading flag. */
        TA_NO_GRADE,
        /** Teaching assistant of the course with the grading flag. */
        TA_CAN_GRADE,
        /** Creator of the course. */
        OWNER,
        /** Platform administrator with no role in the course. */
        ADMIN
    }

    /** What the table expects. */
    enum Result {
        UNAUTHENTICATED, FORBIDDEN, ALLOWED, BODY_REJECTED,
        /**
         * Only for SERVICE_MOCKED rows: 401 without a token and the controller is reached with one. The real decision
         * is taken in a service that is a mock here; the row names the service test that proves it.
         */
        AUTHENTICATED_ONLY,
        /** The controller answered 404 on purpose. */
        NOT_FOUND,
        /** The controller answered 409 on purpose. */
        CONFLICT,
        /** Never expected: a 5xx or an exception escaping the controller. Seen only as an actual outcome. */
        BROKEN
    }

    /** Who decides, which says how much this row proves. */
    enum Layer {
        /** Decided by the security chain, method security or the controller itself: proven here. */
        HTTP,
        /** Decided by a real service wired into this test: proven here. */
        SERVICE_REAL,
        /** Decided by a service that is a mock here: only the HTTP layer is proven; see the named test. */
        SERVICE_MOCKED
    }

    /** One endpoint: how to call it, who may, and why. */
    record Row(String method, String pattern, String body, Map<String, String> variables, Layer layer, String basis,
            Map<Caller, Result> expected) {

        Row {
            if (basis == null || basis.isBlank()) {
                throw new IllegalArgumentException("A row must state its permission or reason: " + method + " " + pattern);
            }
            if (expected.containsValue(Result.AUTHENTICATED_ONLY) && layer != Layer.SERVICE_MOCKED) {
                throw new IllegalArgumentException("AUTHENTICATED_ONLY is only honest for a mocked service: " + method
                        + " " + pattern);
            }
        }

        String key() {
            return method + " " + pattern;
        }

        @Override
        public String toString() {
            return key();
        }
    }

    // ------------------------------------------------------------------ fixed identities and data

    private final UUID owner = UUID.randomUUID();
    private final UUID taNoGrade = UUID.randomUUID();
    private final UUID taCanGrade = UUID.randomUUID();
    private final UUID student = UUID.randomUUID();
    private final UUID plainUser = UUID.randomUUID();
    private final UUID admin = UUID.randomUUID();

    private static final UUID COURSE = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID OTHER_COURSE = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID GRADED_QUIZ = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID PRACTICE_QUIZ = UUID.fromString("00000000-0000-0000-0000-0000000000a2");
    private static final UUID OTHER_COURSE_QUIZ = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    private static final UUID GRADED_ATTEMPT = UUID.fromString("00000000-0000-0000-0000-0000000000c1");
    private static final UUID SECTION = UUID.fromString("00000000-0000-0000-0000-0000000000d1");
    private static final UUID LESSON = UUID.fromString("00000000-0000-0000-0000-0000000000d2");
    private static final UUID ANY = UUID.fromString("00000000-0000-0000-0000-0000000000ee");

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    private RequestMappingHandlerMapping handlerMapping;

    @MockitoBean
    private AccountSessionLookup sessions;
    // Repositories and other modules' APIs behind the real services.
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
    private AssessmentRepository assessments;
    @MockitoBean
    private AssessmentQuestionRepository questions;
    @MockitoBean
    private AssessmentAttemptRepository attempts;
    @MockitoBean
    private AttemptAnswerRepository answers;
    @MockitoBean
    private UserApi userApi;
    @MockitoBean
    private CourseApi courseApi;
    @MockitoBean
    private LearningApi learningApi;
    // Services replaced by mocks (their rows are flagged SERVICE_MOCKED where they own the decision).
    @MockitoBean
    private PreferenceService preferenceService;
    @MockitoBean
    private AuditLogService auditLogService;
    @MockitoBean
    private ReportModerationService reportModerationService;
    @MockitoBean
    private CourseModerationService courseModerationService;
    @MockitoBean
    private AdminStatisticsService adminStatisticsService;
    @MockitoBean
    private UserAdministrationService userAdministrationService;
    @MockitoBean
    private CategoryService categoryService;
    @MockitoBean
    private CatalogService catalogService;
    @MockitoBean
    private DiscussionService discussionService;
    @MockitoBean
    private ReportService reportService;
    @MockitoBean
    private AnnouncementService announcementService;
    @MockitoBean
    private DeadlineReminderService deadlineReminderService;
    @MockitoBean
    private NotificationService notificationService;
    @MockitoBean
    private NotificationPreferenceService notificationPreferenceService;
    @MockitoBean
    private CourseLearnersService courseLearnersService;
    @MockitoBean
    private EnrolmentService enrolmentService;
    @MockitoBean
    private StudyService studyService;
    @MockitoBean
    private OfflineSyncService offlineSyncService;

    @BeforeEach
    void setUp() {
        when(sessions.find(any(UUID.class))).thenReturn(Optional.of(new AccountSession(false, 0)));
        when(userApi.isActive(any())).thenReturn(true);

        // Course roles, as CourseApi.courseRolesOf answers them: a stranger holds none.
        when(courseApi.courseRolesOf(any(), any())).thenReturn(CourseRoles.NONE);
        when(courseApi.courseRolesOf(COURSE, owner)).thenReturn(CourseRoles.courseAdmin());
        when(courseApi.courseRolesOf(COURSE, taNoGrade)).thenReturn(CourseRoles.instructor(false));
        when(courseApi.courseRolesOf(COURSE, taCanGrade)).thenReturn(CourseRoles.instructor(true));
        when(courseApi.findCourse(any())).thenAnswer(call -> Optional.of(new CourseRef(call.getArgument(0), "Course",
                "PUBLISHED", owner, "Owner", null)));
        // Only the student is enrolled, and only in COURSE.
        when(learningApi.isEnrolled(student, COURSE)).thenReturn(true);

        // Course module rows: the same course data as the Course security test.
        CategoryEntity category = new CategoryEntity();
        category.setId(UUID.randomUUID());
        Course course = new Course();
        course.setId(COURSE);
        course.setInstructorId(owner);
        course.setCategory(category);
        course.setStatus(CourseStatus.DRAFT);
        when(courses.findById(COURSE)).thenReturn(Optional.of(course));
        when(courses.findByIdForUpdate(COURSE)).thenReturn(Optional.of(course));
        // The reorder rows send the id of the one chapter that exists, so the owner's request is a valid reorder and
        // any 400 would come from the body, not from the owner being refused.
        Section chapter = new Section();
        chapter.setId(ANY);
        chapter.setPosition(1);
        when(sections.findByCourseIdOrderByPositionAsc(COURSE)).thenReturn(List.of(chapter));
        when(teamMembers.findByCourseIdAndUserId(COURSE, taNoGrade))
                .thenReturn(Optional.of(new CourseTeamMember(COURSE, taNoGrade, false, owner)));
        when(teamMembers.findByCourseIdAndUserId(COURSE, taCanGrade))
                .thenReturn(Optional.of(new CourseTeamMember(COURSE, taCanGrade, true, owner)));

        // Assessment module rows: a published GRADED quiz and a PRACTICE quiz of COURSE, a quiz of OTHER_COURSE, and
        // an attempt of the student that is already GRADED.
        AssessmentEntity graded = quiz(GRADED_QUIZ, COURSE, AssessmentMode.GRADED);
        AssessmentEntity practice = quiz(PRACTICE_QUIZ, COURSE, AssessmentMode.PRACTICE);
        AssessmentEntity otherCourseQuiz = quiz(OTHER_COURSE_QUIZ, OTHER_COURSE, AssessmentMode.GRADED);
        for (AssessmentEntity quiz : List.of(graded, practice, otherCourseQuiz)) {
            when(assessments.findById(quiz.getId())).thenReturn(Optional.of(quiz));
            when(assessments.findByIdForUpdate(quiz.getId())).thenReturn(Optional.of(quiz));
            when(assessments.findCourseIdById(quiz.getId())).thenReturn(Optional.of(quiz.getCourseId()));
        }
        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setId(GRADED_ATTEMPT);
        attempt.setAssessmentId(GRADED_QUIZ);
        attempt.setStudentId(student);
        attempt.setStatus(AttemptStatus.GRADED);
        attempt.setScore(BigDecimal.TEN);
        when(attempts.findById(GRADED_ATTEMPT)).thenReturn(Optional.of(attempt));
        when(attempts.findAssessmentIdById(GRADED_ATTEMPT)).thenReturn(Optional.of(GRADED_QUIZ));
        when(attempts.findStudentIdById(GRADED_ATTEMPT)).thenReturn(Optional.of(student));
        when(attempts.findByIdForGrading(GRADED_ATTEMPT)).thenReturn(Optional.of(attempt));
        when(attempts.findByIdForUpdate(GRADED_ATTEMPT)).thenReturn(Optional.of(attempt));
        when(attempts.save(any())).thenAnswer(call -> call.getArgument(0));
        stubDownstreamDataSoAnAdmittedCallerGetsANormalAnswer(course);
    }

    /**
     * Gives the mocked repositories and services the minimum data an admitted caller needs to get a normal 2xx.
     * Without it a caller who passes the permission check would run into an empty mock and fail with a 404 or a 500,
     * and the table could no longer tell "admitted" from "broken fixture" (see {@link #outcomeOf}).
     */
    private void stubDownstreamDataSoAnAdmittedCallerGetsANormalAnswer(Course course) {
        // Course module: saves echo the entity, lists are empty pages, the category is public, the chapter and the
        // lessons named by the URL variables exist.
        when(courses.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(courses.save(any())).thenAnswer(call -> call.getArgument(0));
        when(courses.findAll(org.mockito.ArgumentMatchers.<org.springframework.data.jpa.domain.Specification<Course>>any(),
                any(org.springframework.data.domain.Pageable.class))).thenReturn(Page.empty());
        CategoryEntity publicCategory = new CategoryEntity();
        publicCategory.setId(ANY);
        publicCategory.setStatus(CategoryStatus.PUBLIC);
        when(categories.findByIdForShare(ANY)).thenReturn(Optional.of(publicCategory));
        Section existingSection = new Section();
        existingSection.setId(SECTION);
        existingSection.setCourse(course);
        existingSection.setPosition(1);
        when(sections.findByIdAndCourseId(SECTION, COURSE)).thenReturn(Optional.of(existingSection));
        when(sections.save(any())).thenAnswer(call -> call.getArgument(0));
        Lesson existingLesson = new Lesson();
        existingLesson.setId(LESSON);
        existingLesson.setSection(existingSection);
        existingLesson.setPosition(1);
        existingLesson.setTitle("Lesson");
        existingLesson.setContentType(ContentType.TEXT);
        existingLesson.setContent("body");
        Lesson orderedLesson = new Lesson();
        orderedLesson.setId(ANY);
        orderedLesson.setSection(existingSection);
        orderedLesson.setPosition(1);
        when(lessons.findByIdAndSectionId(LESSON, SECTION)).thenReturn(Optional.of(existingLesson));
        when(lessons.findBySectionIdOrderByPositionAsc(SECTION)).thenReturn(List.of(orderedLesson));
        when(lessons.save(any())).thenAnswer(call -> call.getArgument(0));
        when(teamMembers.findByUserIdOrderByAddedAtDescIdDesc(any(), any())).thenReturn(Page.empty());
        CourseTeamMember member = new CourseTeamMember(COURSE, ANY, false, owner);
        when(teamMembers.findByCourseIdAndUserId(COURSE, ANY)).thenReturn(Optional.of(member));
        when(teamMembers.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(teamMembers.save(any())).thenAnswer(call -> call.getArgument(0));

        // Assessment module.
        when(assessments.save(any())).thenAnswer(call -> call.getArgument(0));
        when(assessments.findByCourseId(any(), any())).thenReturn(Page.empty());
        when(assessments.findByCourseIdAndLessonId(any(), any(), any())).thenReturn(Page.empty());
        when(assessments.findByCourseIdAndStatus(any(), any(), any())).thenReturn(Page.empty());
        when(assessments.findByCourseIdAndLessonIdAndStatus(any(), any(), any(), any())).thenReturn(Page.empty());
        when(attempts.findByAssessmentId(any(), any())).thenReturn(Page.empty());
        when(attempts.findByAssessmentIdAndStatus(any(), any(), any())).thenReturn(Page.empty());
        when(attempts.findHistory(any(), any())).thenReturn(Page.empty());
        when(courseApi.isAvailableToLearners(any())).thenReturn(true);

        // Mocked services whose answer the controller dereferences.
        when(userAdministrationService.search(any(), any(), any())).thenReturn(Page.empty());
        when(courseModerationService.search(any(), any(), any())).thenReturn(Page.empty());
        when(courseModerationService.changeVisibility(any(), any(), any(), any())).thenAnswer(call ->
                new CourseRef(call.getArgument(1), "Course", "PUBLISHED", owner, "Owner", null));
        when(deadlineReminderService.list(any(), any(), any())).thenReturn(Page.empty());
        when(reportModerationService.list(any(), any())).thenReturn(Page.empty());
        when(auditLogService.search(any(), any())).thenReturn(Page.empty());
        when(enrolmentService.enrol(any(), org.mockito.ArgumentMatchers.anyBoolean(), any()))
                .thenReturn(new EnrolmentService.EnrolResult(null, true));
    }

    private static AssessmentEntity quiz(UUID id, UUID courseId, AssessmentMode mode) {
        AssessmentEntity quiz = new AssessmentEntity();
        quiz.setId(id);
        quiz.setCourseId(courseId);
        quiz.setTitle("Quiz");
        quiz.setMode(mode);
        quiz.setStatus(AssessmentStatus.PUBLISHED);
        quiz.setCreatedBy(UUID.randomUUID());
        return quiz;
    }

    // ------------------------------------------------------------------ expectations

    /** Everyone, even without a token. */
    private static Map<Caller, Result> everyone() {
        Map<Caller, Result> map = new EnumMap<>(Caller.class);
        Arrays.stream(Caller.values()).forEach(c -> map.put(c, Result.ALLOWED));
        return map;
    }

    /** Any signed-in caller; a guest gets 401. */
    private static Map<Caller, Result> anySignedIn() {
        Map<Caller, Result> map = everyone();
        map.put(Caller.GUEST, Result.UNAUTHENTICATED);
        return map;
    }

    /**
     * Any signed-in caller reaches the controller; the real decision is in a mocked service (see the row's basis).
     * A guest gets 401.
     */
    private static Map<Caller, Result> authenticatedOnly() {
        Map<Caller, Result> map = new EnumMap<>(Caller.class);
        Arrays.stream(Caller.values()).forEach(c -> map.put(c, Result.AUTHENTICATED_ONLY));
        map.put(Caller.GUEST, Result.UNAUTHENTICATED);
        return map;
    }

    /** Only the listed callers are let in; a guest gets 401 and everyone else 403. */
    private static Map<Caller, Result> only(Caller... allowed) {
        Map<Caller, Result> map = new EnumMap<>(Caller.class);
        Arrays.stream(Caller.values()).forEach(c -> map.put(c, Result.FORBIDDEN));
        map.put(Caller.GUEST, Result.UNAUTHENTICATED);
        Arrays.stream(allowed).forEach(c -> map.put(c, Result.ALLOWED));
        return map;
    }

    /**
     * Like {@link #only} for one caller, but the admitted caller is expected to get a deliberate business answer
     * (for example 409) from the service after passing the permission check; the row's basis says which.
     */
    private static Map<Caller, Result> onlyWithOutcome(Caller admitted, Result outcome) {
        Map<Caller, Result> map = only(admitted);
        map.put(admitted, outcome);
        return map;
    }

    private static Row row(String method, String pattern, String body, Layer layer, String basis,
            Map<Caller, Result> expected) {
        return new Row(method, pattern, body, Map.of(), layer, basis, expected);
    }

    private static Row rowWith(Map<String, String> variables, String method, String pattern, String body, Layer layer,
            String basis, Map<Caller, Result> expected) {
        return new Row(method, pattern, body, variables, layer, basis, expected);
    }

    // ------------------------------------------------------------------ request bodies (valid, so binding passes)

    private static final String SECTION_BODY = "{\"title\":\"Chapter\"}";
    private static final String LESSON_BODY = "{\"title\":\"Lesson\",\"contentType\":\"TEXT\",\"content\":\"body\"}";
    private static final String ORDER_BODY = "{\"ids\":[\"" + ANY + "\"]}";
    private static final String COURSE_BODY = "{\"title\":\"Course\",\"level\":\"BEGINNER\",\"categoryId\":\"" + ANY
            + "\"}";
    private static final String COURSE_PATCH_BODY = "{\"title\":\"New\",\"expectedVersion\":0}";
    private static final String COURSE_VISIBILITY_BODY = "{\"visibility\":\"PUBLISHED\",\"expectedVersion\":0}";
    private static final String CATEGORY_BODY = "{\"title\":\"Category\",\"status\":\"PUBLIC\"}";
    private static final String CATEGORY_VISIBILITY_BODY = "{\"visibility\":\"PRIVATE\"}";
    private static final String TEAM_ADD_BODY = "{\"userId\":\"" + ANY + "\",\"canGrade\":false}";
    private static final String TEAM_PATCH_BODY = "{\"canGrade\":true}";
    private static final String ASSESSMENT_BODY = "{\"title\":\"Quiz\",\"mode\":\"PRACTICE\"}";
    private static final String QUESTION_BODY = "{\"questionOrder\":1,\"questionType\":\"ESSAY\",\"content\":\"Why?\","
            + "\"points\":1.00}";
    private static final String ASSESSMENT_PATCH_BODY = "{\"title\":\"New title\"}";
    private static final String QUESTION_PATCH_BODY = "{\"points\":2.00}";
    private static final String SUBMIT_BODY = "{\"answers\":[]}";
    private static final String AUTOSAVE_BODY = "{\"revision\":0,\"answers\":[]}";
    private static final String GRADE_BODY = "{\"expectedVersion\":0,\"grades\":[{\"questionId\":\"" + ANY + "\",\"earnedPoints\":1}]}";
    private static final String OFFLINE_BODY = "{\"items\":[{\"localAttemptId\":\"" + ANY + "\",\"assessmentId\":\""
            + PRACTICE_QUIZ + "\",\"score\":1,\"startedAt\":\"2026-01-01T10:00:00Z\","
            + "\"completedAt\":\"2026-01-01T10:10:00Z\"}]}";
    private static final String PREFERENCES_BODY = "{\"fontScale\":100,\"theme\":\"LIGHT\",\"highContrast\":false}";
    private static final String SYNC_BODY = "{\"operations\":[]}";
    private static final String POSITION_BODY = "{\"positionSeconds\":10}";
    private static final String COMMENT_BODY = "{\"content\":\"text\"}";
    private static final String REPORT_BODY = "{\"reason\":\"spam\"}";
    private static final String ANNOUNCEMENT_BODY = "{\"title\":\"Title\",\"content\":\"Content\"}";
    private static final String REMINDER_BODY = "{\"title\":\"Due\",\"dueAt\":\"2030-01-01T10:00:00Z\"}";
    private static final String RESOLUTION_BODY = "{\"decision\":\"DISMISS\"}";
    private static final String STATUS_BODY = "{\"status\":\"LOCKED\"}";
    private static final String MODERATION_BODY = "{\"visibility\":\"HIDDEN\",\"reason\":\"copyright\"}";

    private static final String ADMIN_CHECK = "controller calls currentUser.requireAdmin: platform role ADMIN only";
    private static final String CATEGORY_MANAGE = "@PreAuthorize category:manage (held by the ADMIN role only)";
    private static final String COURSE_OWNER = "course permission checked by CourseAccess (default matrix: only the "
            + "creator, COURSE_ADMIN, holds it; a teaching assistant or stranger gets 403 COURSE_FORBIDDEN)";

    /**
     * The matrix. One row per controller method of the seven modules; the completeness test keeps it in step with
     * the code. Rows are grouped by module.
     */
    static List<Row> matrix() {
        List<Row> rows = new ArrayList<>();

        // ----- Course: public catalogue and categories
        rows.add(row("GET", "/api/v1/courses", null, Layer.HTTP,
                "public catalogue: SecurityConfig.PUBLIC_GET_ENDPOINTS, no token needed", everyone()));
        rows.add(row("GET", "/api/v1/courses/{slug}", null, Layer.HTTP,
                "public catalogue: SecurityConfig.PUBLIC_GET_ENDPOINTS, no token needed", everyone()));
        rows.add(row("GET", "/api/v1/categories", null, Layer.HTTP,
                "public category list: SecurityConfig.PUBLIC_GET_ENDPOINTS, no token needed", everyone()));
        rows.add(row("POST", "/api/v1/categories/add", CATEGORY_BODY, Layer.HTTP, CATEGORY_MANAGE,
                only(Caller.ADMIN)));
        rows.add(row("PATCH", "/api/v1/categories/{categoryId}/visibility", CATEGORY_VISIBILITY_BODY, Layer.HTTP,
                CATEGORY_MANAGE, only(Caller.ADMIN)));
        rows.add(row("GET", "/api/v1/admin/categories", null, Layer.HTTP, CATEGORY_MANAGE, only(Caller.ADMIN)));

        // ----- Course: instructor area
        rows.add(row("GET", "/api/v1/instructor/courses", null, Layer.HTTP,
                "@PreAuthorize course:create, held by ACCOUNT = every signed-in account; the list is the caller's own",
                anySignedIn()));
        rows.add(row("POST", "/api/v1/instructor/courses", COURSE_BODY, Layer.HTTP,
                "@PreAuthorize course:create, held by ACCOUNT = every signed-in account", anySignedIn()));
        rows.add(row("GET", "/api/v1/instructor/courses/{courseId}", null, Layer.SERVICE_REAL,
                COURSE_OWNER + ", permission course:update", only(Caller.OWNER)));
        rows.add(row("PATCH", "/api/v1/instructor/courses/{courseId}", COURSE_PATCH_BODY, Layer.SERVICE_REAL,
                COURSE_OWNER + ", permission course:update", only(Caller.OWNER)));
        rows.add(row("PATCH", "/api/v1/instructor/courses/{courseId}/visibility", COURSE_VISIBILITY_BODY,
                Layer.SERVICE_REAL, COURSE_OWNER + ", permission course:visibility; the owner passes it and then the publish rule refuses the "
                        + "empty fixture course (COURSE_NOT_READY_TO_PUBLISH)", onlyWithOutcome(Caller.OWNER,
                                Result.CONFLICT)));
        rows.add(row("GET", "/api/v1/instructor/courses/{courseId}/team", null, Layer.SERVICE_REAL,
                COURSE_OWNER + ", permission course:team:manage", only(Caller.OWNER)));
        rows.add(row("POST", "/api/v1/instructor/courses/{courseId}/team", TEAM_ADD_BODY, Layer.SERVICE_REAL,
                COURSE_OWNER + ", permission course:team:manage", only(Caller.OWNER)));
        rows.add(row("PATCH", "/api/v1/instructor/courses/{courseId}/team/{userId}", TEAM_PATCH_BODY,
                Layer.SERVICE_REAL, COURSE_OWNER + ", permission course:team:manage", only(Caller.OWNER)));
        rows.add(row("DELETE", "/api/v1/instructor/courses/{courseId}/team/{userId}", null, Layer.SERVICE_REAL,
                COURSE_OWNER + ", permission course:team:manage", only(Caller.OWNER)));
        String content = COURSE_OWNER + ", permission course:content:update";
        rows.add(row("GET", "/api/v1/instructor/courses/{courseId}/sections", null, Layer.SERVICE_REAL,
                "course permission checked by CourseAccess, permission course:content:read (owner and teaching "
                        + "assistants)", only(Caller.OWNER, Caller.TA_NO_GRADE, Caller.TA_CAN_GRADE)));
        rows.add(row("GET", "/api/v1/instructor/assisted-courses", null, Layer.SERVICE_REAL,
                "any signed-in account: the list is the caller's own memberships",
                only(Caller.USER, Caller.STUDENT, Caller.TA_NO_GRADE, Caller.TA_CAN_GRADE, Caller.OWNER,
                        Caller.ADMIN)));
        rows.add(row("POST", "/api/v1/instructor/courses/{courseId}/sections", SECTION_BODY, Layer.SERVICE_REAL,
                content, only(Caller.OWNER)));
        rows.add(row("PATCH", "/api/v1/instructor/courses/{courseId}/sections/{sectionId}", SECTION_BODY,
                Layer.SERVICE_REAL, content, only(Caller.OWNER)));
        rows.add(row("DELETE", "/api/v1/instructor/courses/{courseId}/sections/{sectionId}", null,
                Layer.SERVICE_REAL, content, only(Caller.OWNER)));
        rows.add(row("PUT", "/api/v1/instructor/courses/{courseId}/sections/order", ORDER_BODY, Layer.SERVICE_REAL,
                content, only(Caller.OWNER)));
        rows.add(row("POST", "/api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons", LESSON_BODY,
                Layer.SERVICE_REAL, content, only(Caller.OWNER)));
        rows.add(row("PATCH", "/api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}",
                "{\"title\":\"New\"}", Layer.SERVICE_REAL, content, only(Caller.OWNER)));
        rows.add(row("DELETE", "/api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}", null,
                Layer.SERVICE_REAL, content, only(Caller.OWNER)));
        rows.add(row("PUT", "/api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/order", ORDER_BODY,
                Layer.SERVICE_REAL, content, only(Caller.OWNER)));

        // ----- Learning
        String learningNote = "signed-in only here; the enrolment rule is in StudyService (covered by StudyServiceTest "
                + "and LearningContextLoaderTest)";
        rows.add(row("POST", "/api/v1/learning/courses/{courseId}/enrolment", null, Layer.HTTP,
                "@PreAuthorize enrolment:self, held by ACCOUNT = every signed-in account", anySignedIn()));
        rows.add(row("DELETE", "/api/v1/learning/courses/{courseId}/enrolment", null, Layer.HTTP,
                "@PreAuthorize enrolment:self, held by ACCOUNT = every signed-in account", anySignedIn()));
        rows.add(row("GET", "/api/v1/learning/courses/{courseId}/enrolment", null, Layer.SERVICE_MOCKED,
                "signed-in only here; the caller's own enrolment (EnrolmentServiceTest)", authenticatedOnly()));
        rows.add(row("GET", "/api/v1/learning/my-courses", null, Layer.SERVICE_MOCKED,
                "signed-in only here; the caller's own courses (EnrolmentServiceTest)", authenticatedOnly()));
        rows.add(row("GET", "/api/v1/learning/courses/{courseId}/learners", null, Layer.SERVICE_MOCKED,
                "signed-in only here; the course-team rule (course:learners:read or can_grade) is in "
                        + "CourseLearnersService (CourseLearnersServiceTest, CourseLearnersRbacPostgresTest, "
                        + "LearningRbacSecurityMvcTest)", authenticatedOnly()));
        rows.add(row("GET", "/api/v1/learning/courses/{courseId}/outline", null, Layer.SERVICE_MOCKED, learningNote,
                authenticatedOnly()));
        rows.add(row("GET", "/api/v1/learning/courses/{courseId}/lessons/{lessonId}", null, Layer.SERVICE_MOCKED,
                learningNote, authenticatedOnly()));
        rows.add(row("PUT", "/api/v1/learning/courses/{courseId}/lessons/{lessonId}/position", POSITION_BODY,
                Layer.SERVICE_MOCKED, learningNote, authenticatedOnly()));
        rows.add(row("POST", "/api/v1/learning/courses/{courseId}/lessons/{lessonId}/complete", null,
                Layer.SERVICE_MOCKED, learningNote, authenticatedOnly()));
        rows.add(row("GET", "/api/v1/learning/courses/{courseId}/resume", null, Layer.SERVICE_MOCKED, learningNote,
                authenticatedOnly()));
        rows.add(row("GET", "/api/v1/learning/courses/{courseId}/progress", null, Layer.SERVICE_MOCKED, learningNote,
                authenticatedOnly()));
        rows.add(row("POST", "/api/v1/learning/sync", SYNC_BODY, Layer.SERVICE_MOCKED,
                "signed-in only here; every operation is checked against the caller's enrolment in "
                        + "SyncOperationExecutor (SyncOperationExecutorTest, OfflineSyncServiceTest)", authenticatedOnly()));

        // ----- Assessment (real services)
        String assessmentRoles = "course roles from CourseApi.courseRolesOf + enrolment from LearningApi, decided by "
                + "AccessPolicy; ";
        rows.add(row("GET", "/api/v1/courses/{courseId}/assessments", null, Layer.SERVICE_REAL,
                assessmentRoles + "drafts are visible to assessment:update or assessment:grade holders, others need "
                        + "assessment:take (enrolled); a teaching assistant without can_grade holds neither",
                only(Caller.OWNER, Caller.TA_CAN_GRADE, Caller.STUDENT)));
        rows.add(row("POST", "/api/v1/courses/{courseId}/assessments", ASSESSMENT_BODY, Layer.SERVICE_REAL,
                assessmentRoles + "permission assessment:create (course owner only)", only(Caller.OWNER)));
        rows.add(row("POST", "/api/v1/assessments/{assessmentId}/questions", QUESTION_BODY, Layer.SERVICE_REAL,
                assessmentRoles + "permission assessment:update (course owner only); the owner passes it and then the "
                        + "published fixture quiz refuses new questions (ASSESSMENT_LOCKED)",
                onlyWithOutcome(Caller.OWNER, Result.CONFLICT)));
        String authoringLocked = "; the owner passes it and then the published fixture quiz refuses the change "
                + "(ASSESSMENT_LOCKED)";
        rows.add(row("GET", "/api/v1/assessments/{assessmentId}/authoring", null, Layer.SERVICE_REAL,
                assessmentRoles + "permission assessment:update (course owner only): the view contains the key",
                only(Caller.OWNER)));
        rows.add(row("PATCH", "/api/v1/assessments/{assessmentId}", ASSESSMENT_PATCH_BODY, Layer.SERVICE_REAL,
                assessmentRoles + "permission assessment:update (course owner only)" + authoringLocked,
                onlyWithOutcome(Caller.OWNER, Result.CONFLICT)));
        rows.add(row("PATCH", "/api/v1/assessments/{assessmentId}/questions/{questionId}", QUESTION_PATCH_BODY,
                Layer.SERVICE_REAL, assessmentRoles + "permission assessment:update (course owner only)"
                        + authoringLocked, onlyWithOutcome(Caller.OWNER, Result.CONFLICT)));
        rows.add(row("DELETE", "/api/v1/assessments/{assessmentId}/questions/{questionId}", null,
                Layer.SERVICE_REAL, assessmentRoles + "permission assessment:update (course owner only)"
                        + authoringLocked, onlyWithOutcome(Caller.OWNER, Result.CONFLICT)));
        rows.add(row("POST", "/api/v1/assessments/{assessmentId}/publish", null, Layer.SERVICE_REAL,
                assessmentRoles + "permission assessment:publish (course owner only)", only(Caller.OWNER)));
        rows.add(row("POST", "/api/v1/assessments/{assessmentId}/attempts", null, Layer.SERVICE_REAL,
                assessmentRoles + "permission assessment:take, which only an enrolled student holds",
                only(Caller.STUDENT)));
        rows.add(row("GET", "/api/v1/attempts/{attemptId}", null, Layer.SERVICE_REAL,
                "the attempt must belong to the caller (FORBIDDEN_ATTEMPT) and the caller must hold assessment:take",
                only(Caller.STUDENT)));
        rows.add(row("GET", "/api/v1/assessments/{assessmentId}/attempts", null, Layer.SERVICE_REAL,
                assessmentRoles + "permission assessment:grade (owner, or an assistant with can_grade)",
                only(Caller.OWNER, Caller.TA_CAN_GRADE)));
        rows.add(row("GET", "/api/v1/attempts/{attemptId}/grading", null, Layer.SERVICE_REAL,
                assessmentRoles + "permission assessment:grade (owner, or an assistant with can_grade)",
                only(Caller.OWNER, Caller.TA_CAN_GRADE)));
        rows.add(row("POST", "/api/v1/attempts/{attemptId}/submit", SUBMIT_BODY, Layer.SERVICE_REAL,
                "the attempt must belong to the caller (FORBIDDEN_ATTEMPT) and the caller must hold assessment:take",
                only(Caller.STUDENT)));
        rows.add(row("PUT", "/api/v1/attempts/{attemptId}/answers", AUTOSAVE_BODY, Layer.SERVICE_REAL,
                "the attempt must belong to the caller (FORBIDDEN_ATTEMPT) and the caller must hold assessment:take; "
                        + "the student passes both and then the already GRADED fixture attempt refuses a draft "
                        + "(ATTEMPT_NOT_IN_PROGRESS)", onlyWithOutcome(Caller.STUDENT, Result.CONFLICT)));
        rows.add(row("PUT", "/api/v1/attempts/{attemptId}/grade", GRADE_BODY, Layer.SERVICE_REAL,
                assessmentRoles + "permission assessment:grade (owner, or an assistant with can_grade); the "
                        + "attempt's own student is refused", only(Caller.OWNER, Caller.TA_CAN_GRADE)));
        rows.add(row("GET", "/api/v1/attempts/{attemptId}/result", null, Layer.SERVICE_REAL,
                "the attempt must belong to the caller (FORBIDDEN_ATTEMPT) and the caller must hold assessment:take",
                only(Caller.STUDENT)));

        rows.add(row("GET", "/api/v1/me/attempts", null, Layer.SERVICE_REAL,
                "signed-in only; the rows are filtered by the token subject (AssessmentReviewFixesPostgresTest)",
                anySignedIn()));

        // ----- Offline (real guard and Assessment adapter)
        rows.add(rowWith(Map.of("assessmentId", PRACTICE_QUIZ.toString()), "GET",
                "/api/v1/offline/practice-packages/{assessmentId}", null, Layer.SERVICE_REAL,
                "AssessmentApiAdapter requires an enrolment in the course (403 NOT_ENROLLED), and a PRACTICE quiz",
                only(Caller.STUDENT)));
        rows.add(row("POST", "/api/v1/offline/sync", OFFLINE_BODY, Layer.SERVICE_REAL,
                "any signed-in active account may send the queue; each item is checked against the caller's enrolment "
                        + "and refused per item inside a 200 (OfflineGuardServiceTest, OfflineSyncPostgresTest)",
                anySignedIn()));

        // ----- Accessibility
        String ownData = "signed-in only; the data is the caller's own row, keyed by the token subject "
                + "(PreferenceServiceTest, PreferencePostgresTest)";
        rows.add(row("GET", "/api/v1/me/preferences", null, Layer.HTTP, ownData, anySignedIn()));
        rows.add(row("PUT", "/api/v1/me/preferences", PREFERENCES_BODY, Layer.HTTP, ownData, anySignedIn()));
        rows.add(row("POST", "/api/v1/me/preferences/reset", null, Layer.HTTP, ownData, anySignedIn()));

        // ----- Interaction (decided in the services, which are mocks here)
        rows.add(row("PATCH", "/api/v1/comments/{commentId}", COMMENT_BODY, Layer.SERVICE_MOCKED,
                "signed-in only here; the author-only rule is in DiscussionService (DiscussionServiceTest)",
                authenticatedOnly()));
        rows.add(row("DELETE", "/api/v1/comments/{commentId}", null, Layer.SERVICE_MOCKED,
                "signed-in only here; author or course moderator (canManageCourse) is decided in DiscussionService "
                        + "(DiscussionServiceTest, DiscussionAccessTest)", authenticatedOnly()));
        rows.add(row("POST", "/api/v1/comments/{commentId}/reports", REPORT_BODY, Layer.SERVICE_MOCKED,
                "signed-in only here; who may report is decided in ReportService (ReportServiceTest)", authenticatedOnly()));
        rows.add(row("GET", "/api/v1/courses/{courseId}/announcements", null, Layer.SERVICE_MOCKED,
                "signed-in only here; enrolled learner or course team is decided in AnnouncementService "
                        + "(AnnouncementServiceTest)", authenticatedOnly()));
        rows.add(row("POST", "/api/v1/instructor/courses/{courseId}/announcements", ANNOUNCEMENT_BODY,
                Layer.SERVICE_MOCKED, "signed-in only here; CourseApi.canManageCourse (permission course:update, owner "
                        + "only) is checked in AnnouncementService (AnnouncementServiceTest)", authenticatedOnly()));
        rows.add(row("POST", "/api/v1/instructor/courses/{courseId}/deadline-reminders", REMINDER_BODY,
                Layer.SERVICE_MOCKED, "signed-in only here; CourseApi.canManageCourse (owner only) is checked in "
                        + "DeadlineReminderService (DeadlineReminderServiceTest)", authenticatedOnly()));
        rows.add(row("GET", "/api/v1/instructor/courses/{courseId}/deadline-reminders", null,
                Layer.SERVICE_MOCKED, "signed-in only here; owner only is checked in DeadlineReminderService "
                        + "(DeadlineReminderServiceTest, DeadlineReminderCrudPostgresTest)", authenticatedOnly()));
        rows.add(row("PATCH", "/api/v1/instructor/courses/{courseId}/deadline-reminders/{reminderId}", "{\"title\":\"New\"}",
                Layer.SERVICE_MOCKED, "signed-in only here; owner only is checked in DeadlineReminderService "
                        + "(DeadlineReminderServiceTest, DeadlineReminderCrudPostgresTest)", authenticatedOnly()));
        rows.add(row("DELETE", "/api/v1/instructor/courses/{courseId}/deadline-reminders/{reminderId}", null,
                Layer.SERVICE_MOCKED, "signed-in only here; owner only is checked in DeadlineReminderService "
                        + "(DeadlineReminderServiceTest, DeadlineReminderCrudPostgresTest)", authenticatedOnly()));
        rows.add(row("GET", "/api/v1/lessons/{lessonId}/discussion", null, Layer.SERVICE_MOCKED,
                "signed-in only here; enrolled learner, course team or admin is decided in DiscussionAccess "
                        + "(DiscussionAccessTest)", authenticatedOnly()));
        rows.add(row("POST", "/api/v1/lessons/{lessonId}/discussion", COMMENT_BODY, Layer.SERVICE_MOCKED,
                "signed-in only here; enrolled learner or course team is decided in DiscussionAccess "
                        + "(DiscussionAccessTest)", authenticatedOnly()));
        String notifications = "signed-in only; notifications are the caller's own (NotificationServiceTest)";
        rows.add(row("GET", "/api/v1/notifications", null, Layer.SERVICE_MOCKED, notifications, authenticatedOnly()));
        rows.add(row("GET", "/api/v1/notifications/unread-count", null, Layer.SERVICE_MOCKED, notifications,
                authenticatedOnly()));
        rows.add(row("GET", "/api/v1/notification-preferences", null, Layer.SERVICE_MOCKED,
                "any signed-in account, own preferences only (the controller passes the caller's id to "
                        + "NotificationPreferenceService; NotificationPreferencePostgresTest)", authenticatedOnly()));
        rows.add(row("PATCH", "/api/v1/notification-preferences", "{\"emailEnabled\":true}", Layer.SERVICE_MOCKED,
                "any signed-in account, own preferences only (the controller passes the caller's id to "
                        + "NotificationPreferenceService; NotificationPreferencePostgresTest)", authenticatedOnly()));
        rows.add(row("PATCH", "/api/v1/notifications/{notificationId}/read", null, Layer.SERVICE_MOCKED,
                notifications, authenticatedOnly()));
        rows.add(row("POST", "/api/v1/notifications/read-all", null, Layer.SERVICE_MOCKED, notifications,
                authenticatedOnly()));

        // ----- Administration
        rows.add(row("GET", "/api/v1/admin/users", null, Layer.HTTP, ADMIN_CHECK, only(Caller.ADMIN)));
        rows.add(row("PATCH", "/api/v1/admin/users/{userId}/status", STATUS_BODY, Layer.HTTP, ADMIN_CHECK,
                only(Caller.ADMIN)));
        rows.add(row("GET", "/api/v1/admin/courses", null, Layer.HTTP, ADMIN_CHECK, only(Caller.ADMIN)));
        rows.add(row("PATCH", "/api/v1/admin/courses/{courseId}/visibility", MODERATION_BODY, Layer.HTTP,
                "@PreAuthorize course:moderate (held by the ADMIN role only)", only(Caller.ADMIN)));
        rows.add(row("GET", "/api/v1/admin/reports", null, Layer.HTTP, ADMIN_CHECK, only(Caller.ADMIN)));
        rows.add(row("GET", "/api/v1/admin/reports/{reportId}", null, Layer.HTTP, ADMIN_CHECK, only(Caller.ADMIN)));
        rows.add(row("POST", "/api/v1/admin/reports/{reportId}/resolution", RESOLUTION_BODY, Layer.HTTP, ADMIN_CHECK,
                only(Caller.ADMIN)));
        rows.add(row("GET", "/api/v1/admin/audit-log", null, Layer.HTTP, ADMIN_CHECK, only(Caller.ADMIN)));
        rows.add(row("GET", "/api/v1/admin/dashboard", null, Layer.HTTP, ADMIN_CHECK, only(Caller.ADMIN)));

        return rows;
    }

    static Stream<Row> rows() {
        return matrix().stream();
    }

    // ------------------------------------------------------------------ running one request

    private String tokenOf(Caller caller) {
        UUID id = switch (caller) {
            case GUEST -> null;
            case USER -> plainUser;
            case STUDENT -> student;
            case TA_NO_GRADE -> taNoGrade;
            case TA_CAN_GRADE -> taCanGrade;
            case OWNER -> owner;
            case ADMIN -> admin;
        };
        if (id == null) {
            return null;
        }
        List<String> roles = caller == Caller.ADMIN ? List.of("ADMIN") : List.of("USER");
        return "Bearer " + jwtUtils.generateAccessToken(id, "someone@example.test", roles, 0);
    }

    private static String urlOf(Row row) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("slug", "some-course");
        values.put("courseId", COURSE.toString());
        values.put("sectionId", SECTION.toString());
        values.put("lessonId", LESSON.toString());
        values.put("userId", ANY.toString());
        values.put("categoryId", ANY.toString());
        values.put("commentId", ANY.toString());
        values.put("reportId", ANY.toString());
        values.put("notificationId", ANY.toString());
        values.put("reminderId", ANY.toString());
        values.put("assessmentId", GRADED_QUIZ.toString());
        values.put("attemptId", GRADED_ATTEMPT.toString());
        values.put("questionId", ANY.toString());
        values.putAll(row.variables());
        String url = row.pattern();
        for (Map.Entry<String, String> e : values.entrySet()) {
            url = url.replace("{" + e.getKey() + "}", e.getValue());
        }
        assertThat(url).as("every path variable of %s has a value", row.key()).doesNotContain("{");
        return url;
    }

    private MockHttpServletResponse send(String method, String url, String body, Caller caller) throws Exception {
        var builder = request(HttpMethod.valueOf(method), url);
        String token = tokenOf(caller);
        if (token != null) {
            builder.header(HttpHeaders.AUTHORIZATION, token);
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(builder).andReturn().getResponse();
    }

    /** The response of {@code caller} to the row's request, reduced to what the matrix distinguishes. */
    /** What the last call really returned, for the failure message of a mismatch. */
    private String lastObserved = "";

    private Result outcomeOf(Row row, Caller caller) throws Exception {
        MockHttpServletResponse response;
        try {
            response = send(row.method(), urlOf(row), row.body(), caller);
        } catch (jakarta.servlet.ServletException e) {
            // The controller was entered and then failed. Only AUTHENTICATED_ONLY rows tolerate that (see the caller).
            lastObserved = "exception " + e.getCause();
            return Result.BROKEN;
        }
        int status = response.getStatus();
        lastObserved = "HTTP " + status + " " + codeOf(response);
        if (status == 401) {
            return Result.UNAUTHENTICATED;
        }
        if (status == 403) {
            return Result.FORBIDDEN;
        }
        if (status == 400 && "VALIDATION_ERROR".equals(codeOf(response))) {
            return Result.BODY_REJECTED;
        }
        if (status == 404) {
            return Result.NOT_FOUND;
        }
        if (status == 409) {
            return Result.CONFLICT;
        }
        if (status >= 500) {
            return Result.BROKEN;
        }
        return Result.ALLOWED;
    }

    private static String codeOf(MockHttpServletResponse response) {
        try {
            return JsonPath.read(response.getContentAsString(), "$.code");
        } catch (Exception e) {
            return "";
        }
    }

    private int statusOf(String method, String url, String body, Caller caller) throws Exception {
        return send(method, url, body, caller).getStatus();
    }

    private String codeOfCall(String method, String url, String body, Caller caller) throws Exception {
        return codeOf(send(method, url, body, caller));
    }

    // ------------------------------------------------------------------ the table

    @ParameterizedTest(name = "{0}")
    @MethodSource("rows")
    void everyCallerGetsTheStatusTheMatrixExpects(Row row) throws Exception {
        List<String> mismatches = new ArrayList<>();
        for (Caller caller : Caller.values()) {
            Result expected = row.expected().get(caller);
            Result actual = outcomeOf(row, caller);
            if (expected == Result.AUTHENTICATED_ONLY && (actual == Result.ALLOWED || actual == Result.NOT_FOUND
                    || actual == Result.CONFLICT || actual == Result.BROKEN)) {
                // The mocked service decides here; reaching the controller is all this row claims.
                actual = Result.AUTHENTICATED_ONLY;
            }
            if (actual != expected) {
                mismatches.add(caller + ": expected " + expected + " but got " + actual + " (" + lastObserved + ")");
            }
        }
        assertThat(mismatches).as("%s (%s: %s)", row.key(), row.layer(), row.basis()).isEmpty();
    }

    // ------------------------------------------------------------------ completeness

    /** Packages of the controllers this matrix covers. */
    private static final List<String> COVERED_PACKAGES = Stream.of("course", "learning", "assessment", "offline",
            "accessibility", "interaction", "admin").map(module -> "com.project.online_platform." + module + ".")
            .toList();

    private Set<String> mappedEndpoints() {
        Set<String> keys = new TreeSet<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMapping.getHandlerMethods().entrySet()) {
            String controller = entry.getValue().getBeanType().getName();
            if (COVERED_PACKAGES.stream().noneMatch(controller::startsWith)) {
                continue;
            }
            RequestMappingInfo info = entry.getKey();
            assertThat(info.getPathPatternsCondition()).as("path patterns of %s", entry.getValue()).isNotNull();
            assertThat(info.getMethodsCondition().getMethods())
                    .as("%s must declare its HTTP method, otherwise it answers every method", entry.getValue())
                    .isNotEmpty();
            info.getPathPatternsCondition().getPatterns().forEach(pattern ->
                    info.getMethodsCondition().getMethods().forEach(method ->
                            keys.add(method.name() + " " + pattern.getPatternString())));
        }
        return keys;
    }

    @Test
    void everyControllerOfTheCoveredModulesIsRegisteredInThisSlice() {
        // Scan the classpath, not the slice: a controller left out of @WebMvcTest has no handler mapping, so the
        // mapping-based check below could never see it.
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        scanner.addIncludeFilter(new AnnotationTypeFilter(Controller.class));
        Set<String> onClasspath = new TreeSet<>();
        for (String prefix : COVERED_PACKAGES) {
            scanner.findCandidateComponents(prefix.substring(0, prefix.length() - 1))
                    .forEach(definition -> onClasspath.add(definition.getBeanClassName()));
        }
        Set<String> registered = Arrays.stream(ApiPermissionMatrixMvcTest.class.getAnnotation(WebMvcTest.class)
                .controllers()).map(Class::getName).collect(java.util.stream.Collectors.toCollection(TreeSet::new));

        Set<String> missing = new TreeSet<>(onClasspath);
        missing.removeAll(registered);

        assertThat(onClasspath).as("the scan must find controllers, otherwise this test proves nothing").isNotEmpty();
        assertThat(missing)
                .as("Controllers of the covered modules missing from the @WebMvcTest list of "
                        + "ApiPermissionMatrixMvcTest: register them and add a row for each endpoint")
                .isEmpty();
    }

    @Test
    void everyEndpointIsDeclaredInTheMatrix() {
        Set<String> declared = new TreeSet<>();
        matrix().forEach(row -> declared.add(row.key()));

        Set<String> undeclared = mappedEndpoints();
        undeclared.removeAll(declared);

        assertThat(undeclared)
                .as("Endpoints without a row in ApiPermissionMatrixMvcTest.matrix(): add a row that states who may "
                        + "call each one and why")
                .isEmpty();
    }

    @Test
    void everyRowNamesAnEndpointThatStillExists() {
        Set<String> mapped = mappedEndpoints();
        Set<String> stale = new TreeSet<>();
        matrix().forEach(row -> stale.add(row.key()));
        stale.removeAll(mapped);

        assertThat(stale).as("Rows of the matrix whose endpoint was removed or renamed").isEmpty();
    }

    @Test
    void theMatrixHasNoDuplicateRowsAndEveryRowCoversEveryCaller() {
        Set<String> seen = new TreeSet<>();
        for (Row row : matrix()) {
            assertThat(seen.add(row.key())).as("duplicate row %s", row.key()).isTrue();
            assertThat(row.expected().keySet()).as(row.key()).containsExactlyInAnyOrder(Caller.values());
        }
    }

    // ------------------------------------------------------------------ the cases the plan names explicitly

    private static final String GRADE_URL = "/api/v1/attempts/" + GRADED_ATTEMPT + "/grade";
    private static final String PUBLISH_GRADES_URL = "/api/v1/assessments/" + GRADED_QUIZ + "/publish-grades";

    @Test
    void thePublishGradesRouteWasRemovedAndNoCallerReachesIt() throws Exception {
        // Owner decision 21/12/2026: grades are shown at submit, so the route and its permission no longer exist. An
        // authenticated owner gets the framework's 404 (or 405 from the resource handler), never a service answer.
        assertThat(statusOf("POST", PUBLISH_GRADES_URL, null, Caller.OWNER)).isIn(404, 405);
        assertThat(statusOf("POST", PUBLISH_GRADES_URL, null, Caller.STUDENT)).isIn(404, 405);
        assertThat(statusOf("POST", PUBLISH_GRADES_URL, null, Caller.GUEST)).isEqualTo(401);
    }

    @Test
    void aStudentWhoseAttemptIsAlreadyGradedCannotGradeItAgain() throws Exception {
        // The attempt is the student's own and is GRADED: being its author gives no grading power.
        assertThat(statusOf("PUT", GRADE_URL, GRADE_BODY, Caller.STUDENT)).isEqualTo(403);
        assertThat(codeOfCall("PUT", GRADE_URL, GRADE_BODY, Caller.STUDENT)).isEqualTo("ASSESSMENT_FORBIDDEN");
    }

    @Test
    void aStudentOfOneCourseCannotUseTheAuthoringApiOfAnotherCourse() throws Exception {
        String createInOtherCourse = "/api/v1/courses/" + OTHER_COURSE + "/assessments";
        String questionInOtherCourse = "/api/v1/assessments/" + OTHER_COURSE_QUIZ + "/questions";
        String publishInOtherCourse = "/api/v1/assessments/" + OTHER_COURSE_QUIZ + "/publish";

        // The student is enrolled in COURSE only; in OTHER_COURSE the same account holds no role at all.
        assertThat(statusOf("POST", createInOtherCourse, ASSESSMENT_BODY, Caller.STUDENT)).isEqualTo(403);
        assertThat(statusOf("POST", questionInOtherCourse, QUESTION_BODY, Caller.STUDENT)).isEqualTo(403);
        assertThat(statusOf("POST", publishInOtherCourse, null, Caller.STUDENT)).isEqualTo(403);
        assertThat(codeOfCall("POST", createInOtherCourse, ASSESSMENT_BODY, Caller.STUDENT))
                .isEqualTo("ASSESSMENT_FORBIDDEN");
        // The creator of COURSE is a stranger in OTHER_COURSE too: ownership does not carry over.
        assertThat(statusOf("POST", createInOtherCourse, ASSESSMENT_BODY, Caller.OWNER)).isEqualTo(403);
        assertThat(statusOf("POST", publishInOtherCourse, null, Caller.OWNER)).isEqualTo(403);
    }

    @Test
    void aTeachingAssistantWithoutCanGradeCannotGradeAndOneWithItCan() throws Exception {
        assertThat(statusOf("PUT", GRADE_URL, GRADE_BODY, Caller.TA_NO_GRADE)).isEqualTo(403);
        assertThat(codeOfCall("PUT", GRADE_URL, GRADE_BODY, Caller.TA_NO_GRADE)).isEqualTo("ASSESSMENT_FORBIDDEN");
        assertThat(statusOf("GET", "/api/v1/attempts/" + GRADED_ATTEMPT + "/grading", null, Caller.TA_NO_GRADE))
                .isEqualTo(403);
        // With the flag on, the request passes authorization and meets the body's unknown question (400 from the
        // service), not a 403.
        assertThat(statusOf("PUT", GRADE_URL, GRADE_BODY, Caller.TA_CAN_GRADE)).isEqualTo(400);
    }

    @Test
    void theOnlyEndpointsOpenWithoutATokenAreTheDocumentedPublicRoutes() {
        List<String> open = new ArrayList<>();
        for (Row row : matrix()) {
            if (row.expected().get(Caller.GUEST) != Result.UNAUTHENTICATED) {
                open.add(row.key());
            }
        }

        assertThat(open).containsExactlyInAnyOrder("GET /api/v1/courses", "GET /api/v1/courses/{slug}",
                "GET /api/v1/categories");
    }

    @Test
    void anUnauthenticatedRequestGets401() throws Exception {
        assertThat(statusOf("PUT", GRADE_URL, GRADE_BODY, Caller.GUEST)).isEqualTo(401);
        assertThat(statusOf("POST", "/api/v1/courses/" + COURSE + "/assessments", ASSESSMENT_BODY, Caller.GUEST))
                .isEqualTo(401);
    }
}
