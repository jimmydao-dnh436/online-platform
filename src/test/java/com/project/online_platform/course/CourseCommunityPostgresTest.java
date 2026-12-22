package com.project.online_platform.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;
import com.project.online_platform.support.HttpPostgresTestBase;

/**
 * Course, enrolment, discussion and reminder rules that only the whole application on PostgreSQL can prove: the
 * schema constraints, row locks between two transactions, and the HTTP answers a client sees.
 */
@AutoConfigureMockMvc
class CourseCommunityPostgresTest extends HttpPostgresTestBase {

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final List<UUID> touchedCourses = new ArrayList<>();
    private final List<UUID> admins = new ArrayList<>();

    /** Runs before the base class: removes the rows that reference the seeded courses and administrators. */
    @AfterEach
    void removeCommunityRows() {
        for (UUID course : touchedCourses) {
            await().atMost(TIMEOUT).until(() -> count("SELECT count(*) FROM event_publication "
                    + "WHERE completion_date IS NULL AND serialized_event LIKE ?", "%" + course + "%") == 0);
            jdbc.update("DELETE FROM event_publication WHERE serialized_event LIKE ?", "%" + course + "%");
            jdbc.update("DELETE FROM comments WHERE course_id = ?", course);
            jdbc.update("DELETE FROM course_announcements WHERE course_id = ?", course);
            jdbc.update("DELETE FROM audit_entry_details WHERE audit_entry_id IN "
                    + "(SELECT id FROM audit_entries WHERE target_id = ?)", course);
            jdbc.update("DELETE FROM audit_entries WHERE target_id = ?", course);
        }
        touchedCourses.clear();
        admins.clear();
    }

    private UUID course(UUID owner) {
        UUID course = seedCourse(owner);
        touchedCourses.add(course);
        return course;
    }

    private UUID section(UUID course) {
        UUID section = UUID.randomUUID();
        jdbc.update("INSERT INTO sections (id, course_id, title, position) VALUES (?, ?, 'Chapter', 1)", section,
                course);
        return section;
    }

    private UUID lesson(UUID section) {
        UUID lesson = UUID.randomUUID();
        jdbc.update("INSERT INTO lessons (id, id_section, title, content_type, content, position) "
                + "VALUES (?, ?, 'Text', 'TEXT', 'lesson-body', 1)", lesson, section);
        return lesson;
    }

    private UUID comment(UUID course, UUID lesson, UUID author, UUID parent) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO comments (id, lesson_id, course_id, author_id, parent_id, content, status, "
                + "created_at, updated_at) VALUES (?, ?, ?, ?, ?, 'hello', 'VISIBLE', now(), now())",
                id, lesson, course, author, parent);
        return id;
    }

    private void setStatus(UUID course, String status) {
        jdbc.update("UPDATE courses SET status = ? WHERE id = ?", status, course);
    }

    private String column(UUID course, String column) {
        return jdbc.queryForObject("SELECT " + column + "::text FROM courses WHERE id = ?", String.class, course);
    }

    private String username(UUID user) {
        return jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class, user);
    }

    private String email(UUID user) {
        return jdbc.queryForObject("SELECT email FROM users WHERE id = ?", String.class, user);
    }

    private MockHttpServletResponse call(MockHttpServletRequestBuilder request, UUID caller) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, bearer(caller))).andReturn().getResponse();
    }

    private MockHttpServletResponse asAdmin(MockHttpServletRequestBuilder request, UUID admin) throws Exception {
        String token = jwtUtils.generateAccessToken(admin, "admin@example.test", List.of("ADMIN"), 0);
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn().getResponse();
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static <T> T read(MockHttpServletResponse response, String path) throws Exception {
        return JsonPath.read(response.getContentAsString(), path);
    }

    private static void assertProblem(MockHttpServletResponse response, int status, String code) throws Exception {
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(status);
        assertThat(CourseCommunityPostgresTest.<String>read(response, "$.code")).isEqualTo(code);
    }

    private MockHttpServletResponse addAssistantByHttp(UUID course, UUID owner, String body) throws Exception {
        return call(json(post("/api/v1/instructor/courses/{c}/team", course), body), owner);
    }

    private MockHttpServletResponse enrolByHttp(UUID course, UUID learner) throws Exception {
        return call(post("/api/v1/learning/courses/{c}/enrolment", course), learner);
    }

    // ------------------------------------------------------------------ lessons with comments

    @Test
    void aLessonAndItsSectionCanBeDeletedAfterSomeoneCommented() throws Exception {
        UUID owner = seedUser();
        UUID course = course(owner);
        setStatus(course, "DRAFT");
        UUID section = section(course);
        UUID lesson = lesson(section);
        UUID comment = comment(course, lesson, owner, null);

        MockHttpServletResponse deleted = call(delete("/api/v1/instructor/courses/{c}/sections/{s}/lessons/{l}",
                course, section, lesson), owner);

        assertThat(deleted.getStatus()).as(deleted.getContentAsString()).isEqualTo(204);
        assertThat(call(delete("/api/v1/instructor/courses/{c}/sections/{s}", course, section), owner).getStatus())
                .isEqualTo(204);
        // The comment is kept for reports and audit; its lesson is gone, so no discussion lists it any more.
        assertThat(count("SELECT count(*) FROM comments WHERE id = ?", comment)).isEqualTo(1);
        assertThat(call(get("/api/v1/lessons/{l}/discussion", lesson), owner).getStatus()).isEqualTo(404);
    }

    // ------------------------------------------------------------------ hidden courses

    @Test
    void aHiddenCourseTakesNoAnnouncementAndNoEnrolment() throws Exception {
        UUID owner = seedUser();
        UUID course = course(owner);
        setStatus(course, "HIDDEN");

        assertProblem(call(json(post("/api/v1/instructor/courses/{c}/announcements", course),
                "{\"title\":\"News\",\"content\":\"Body\"}"), owner), 409, "COURSE_HIDDEN");
        assertProblem(enrolByHttp(course, seedUser()), 409, "COURSE_NOT_PUBLISHED");
        assertThat(count("SELECT count(*) FROM course_announcements WHERE course_id = ?", course)).isZero();
    }

    @Test
    void anAdministratorHideOfACourseItsOwnerHidLocksItAgainstTheOwner() throws Exception {
        UUID owner = seedUser();
        UUID admin = seedUser();
        UUID course = course(owner);
        setStatus(course, "HIDDEN");

        MockHttpServletResponse hidden = asAdmin(json(patch("/api/v1/admin/courses/{c}/visibility", course),
                "{\"visibility\":\"HIDDEN\",\"reason\":\"copyright\"}"), admin);

        assertThat(hidden.getStatus()).as(hidden.getContentAsString()).isEqualTo(200);
        assertThat(column(course, "hidden_by_admin")).isEqualTo("true");
        assertThat(CourseCommunityPostgresTest.<Boolean>read(hidden, "$.hiddenByAdmin")).isTrue();
        assertThat(jdbc.queryForObject("SELECT detail_value FROM audit_entry_details d JOIN audit_entries a "
                + "ON a.id = d.audit_entry_id WHERE a.target_id = ? AND d.detail_key = 'before'", String.class, course))
                .isEqualTo("HIDDEN");
        MockHttpServletResponse listed = asAdmin(get("/api/v1/admin/courses").param("q", "Course " + course), admin);
        assertThat(CourseCommunityPostgresTest.<Boolean>read(listed, "$.content[0].hiddenByAdmin")).isTrue();

        long version = Long.parseLong(column(course, "version"));
        assertProblem(call(json(patch("/api/v1/instructor/courses/{c}/visibility", course),
                "{\"visibility\":\"PUBLISHED\",\"expectedVersion\":" + version + "}"), owner), 409,
                "COURSE_HIDDEN_BY_ADMIN");
    }

    // ------------------------------------------------------------------ private categories

    @Test
    void aCourseOfAPrivateCategoryLeavesTheCatalogueAndTakesNoNewEnrolment() throws Exception {
        UUID owner = seedUser();
        UUID course = course(owner);
        UUID enrolled = seedUser();
        enrol(enrolled, course);
        jdbc.update("UPDATE categories SET status = 'PRIVATE' WHERE id = (SELECT category_id FROM courses "
                + "WHERE id = ?)", course);

        MockHttpServletResponse list = mvc.perform(get("/api/v1/courses").param("keyword", "Course " + course))
                .andReturn().getResponse();
        assertThat(CourseCommunityPostgresTest.<Integer>read(list, "$.page.totalElements")).isZero();
        assertProblem(mvc.perform(get("/api/v1/courses/{slug}", "course-" + course)).andReturn().getResponse(), 404,
                "COURSE_NOT_FOUND");
        assertProblem(enrolByHttp(course, seedUser()), 409, "COURSE_NOT_OPEN_FOR_ENROLMENT");
        assertProblem(enrolByHttp(course, enrolled), 409, "ALREADY_ENROLLED");
        assertThat(call(get("/api/v1/learning/courses/{c}/outline", course), enrolled).getStatus()).isEqualTo(200);
        assertThat(call(get("/api/v1/instructor/courses/{c}", course), owner).getStatus()).isEqualTo(200);
    }

    @Test
    void thePublicCategoryListDoesNotNameTheAdministratorWhoCreatedIt() throws Exception {
        UUID owner = seedUser();
        course(owner);

        MockHttpServletResponse publicList = mvc.perform(get("/api/v1/categories")).andReturn().getResponse();
        MockHttpServletResponse adminList = asAdmin(get("/api/v1/admin/categories").param("size", "50"), seedUser());

        assertThat(publicList.getContentAsString()).contains("\"slug\"").doesNotContain("createdBy");
        assertThat(adminList.getContentAsString()).contains("createdBy");
    }

    // ------------------------------------------------------------------ teaching assistants

    @Test
    void anEnrolledLearnerCannotBecomeAnAssistantUntilTheyLeave() throws Exception {
        UUID owner = seedUser();
        UUID course = course(owner);
        UUID learner = seedUser();
        enrol(learner, course);
        String body = "{\"userId\":\"" + learner + "\"}";

        assertProblem(addAssistantByHttp(course, owner, body), 409, "TEAM_USER_ENROLLED");

        jdbc.update("UPDATE enrolments SET status = 'DROPPED' WHERE user_id = ? AND course_id = ?", learner, course);
        assertThat(addAssistantByHttp(course, owner, body).getStatus()).isEqualTo(201);
    }

    @Test
    void aMemberOfTheCourseTeamCannotEnrol() throws Exception {
        UUID owner = seedUser();
        UUID course = course(owner);
        UUID assistant = seedUser();
        addAssistant(course, assistant, owner, false);

        assertProblem(enrolByHttp(course, assistant), 409, "COURSE_TEAM_CANNOT_ENROL");
        assertProblem(enrolByHttp(course, owner), 409, "COURSE_TEAM_CANNOT_ENROL");
    }

    @Test
    void anEnrolmentThatRacesTheAssistantAppointmentWaitsAndIsRefused() throws Exception {
        UUID owner = seedUser();
        UUID course = course(owner);
        UUID person = seedUser();

        CompletableFuture<MockHttpServletResponse> enrolment = new TransactionTemplate(transactionManager)
                .execute(status -> {
                    // What the team service does: lock the course row, then insert the member, not yet committed.
                    jdbc.queryForObject("SELECT id FROM courses WHERE id = ? FOR NO KEY UPDATE", UUID.class, course);
                    addAssistant(course, person, owner, false);
                    CompletableFuture<MockHttpServletResponse> other = inBackground(() -> enrolByHttp(course, person));
                    awaitBlockedOrDone(other);
                    return other;
                });

        assertProblem(enrolment.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS), 409, "COURSE_TEAM_CANNOT_ENROL");
        assertThat(count("SELECT count(*) FROM enrolments WHERE course_id = ?", course)).isZero();
    }

    @Test
    void anAssistantIsAddedByEmailOrUsernameAndShownByName() throws Exception {
        UUID owner = seedUser();
        UUID course = course(owner);
        UUID byEmail = seedUser();
        UUID byName = seedUser();

        MockHttpServletResponse first = addAssistantByHttp(course, owner, "{\"email\":\"" + email(byEmail) + "\"}");
        MockHttpServletResponse second = addAssistantByHttp(course, owner,
                "{\"username\":\"" + username(byName).toUpperCase() + "\",\"canGrade\":true}");

        assertThat(first.getStatus()).as(first.getContentAsString()).isEqualTo(201);
        assertThat(CourseCommunityPostgresTest.<String>read(first, "$.userId")).isEqualTo(byEmail.toString());
        assertThat(CourseCommunityPostgresTest.<String>read(first, "$.username")).isEqualTo(username(byEmail));
        assertThat(CourseCommunityPostgresTest.<String>read(first, "$.displayName")).startsWith("Test ");
        assertThat(CourseCommunityPostgresTest.<String>read(second, "$.userId")).isEqualTo(byName.toString());
        MockHttpServletResponse team = call(get("/api/v1/instructor/courses/{c}/team", course), owner);
        assertThat(CourseCommunityPostgresTest.<List<String>>read(team, "$.members[*].username"))
                .containsExactly(username(byEmail), username(byName));
        // The email is not echoed back: an owner who added by username must not learn it.
        assertThat(team.getContentAsString()).doesNotContain("@example.test");

        assertProblem(addAssistantByHttp(course, owner, "{}"), 400, "VALIDATION_ERROR");
        assertProblem(addAssistantByHttp(course, owner,
                "{\"email\":\"a@b.test\",\"username\":\"x\"}"), 400, "VALIDATION_ERROR");
        assertProblem(addAssistantByHttp(course, owner, "{\"email\":\"nobody@example.test\"}"), 400,
                "TEAM_USER_NOT_AVAILABLE");
        UUID locked = seedUser();
        jdbc.update("UPDATE users SET status = 'LOCKED' WHERE id = ?", locked);
        assertProblem(addAssistantByHttp(course, owner, "{\"username\":\"" + username(locked) + "\"}"), 400,
                "TEAM_USER_NOT_AVAILABLE");
    }

    @Test
    void anAssistantListsTheirCoursesAndReadsTheContentButCannotChangeIt() throws Exception {
        UUID owner = seedUser();
        UUID course = course(owner);
        setStatus(course, "DRAFT");
        UUID section = section(course);
        UUID lesson = lesson(section);
        UUID assistant = seedUser();
        addAssistant(course, assistant, owner, true);

        MockHttpServletResponse mine = call(get("/api/v1/instructor/assisted-courses"), assistant);
        assertThat(mine.getStatus()).as(mine.getContentAsString()).isEqualTo(200);
        assertThat(CourseCommunityPostgresTest.<String>read(mine, "$.content[0].courseId"))
                .isEqualTo(course.toString());
        assertThat(CourseCommunityPostgresTest.<Boolean>read(mine, "$.content[0].canGrade")).isTrue();
        assertThat(CourseCommunityPostgresTest.<String>read(mine, "$.content[0].ownerName")).startsWith("Test ");
        assertThat(CourseCommunityPostgresTest.<Integer>read(mine, "$.page.totalElements")).isEqualTo(1);
        assertThat(CourseCommunityPostgresTest.<Integer>read(
                call(get("/api/v1/instructor/assisted-courses"), owner), "$.page.totalElements")).isZero();

        MockHttpServletResponse content = call(get("/api/v1/instructor/courses/{c}/sections", course), assistant);
        assertThat(content.getStatus()).as(content.getContentAsString()).isEqualTo(200);
        assertThat(CourseCommunityPostgresTest.<String>read(content, "$[0].lessons[0].content"))
                .isEqualTo("lesson-body");
        assertThat(call(get("/api/v1/lessons/{l}/discussion", lesson), assistant).getStatus()).isEqualTo(200);
        assertThat(call(delete("/api/v1/instructor/courses/{c}/sections/{s}/lessons/{l}", course, section, lesson),
                assistant).getStatus()).isEqualTo(403);
        assertThat(call(get("/api/v1/instructor/courses/{c}/sections", course), seedUser()).getStatus())
                .isEqualTo(403);
        assertThat(count("SELECT count(*) FROM enrolments WHERE course_id = ?", course)).isZero();
    }

    @Test
    void aHiddenCourseTakesNoNewOrEditedReminderButLetsOneBeDeleted() throws Exception {
        UUID owner = seedUser();
        UUID course = course(owner);
        String due = Instant.now().plus(3, ChronoUnit.DAYS).toString();
        String reminders = "/api/v1/instructor/courses/{c}/deadline-reminders";
        String body = "{\"title\":\"Due\",\"dueAt\":\"" + due + "\"}";
        String reminder = read(call(json(post(reminders, course), body), owner), "$.id");
        setStatus(course, "HIDDEN");

        assertProblem(call(json(post(reminders, course), body), owner), 409, "COURSE_HIDDEN");
        assertProblem(call(json(patch(reminders + "/{r}", course, reminder), "{\"title\":\"New\"}"), owner), 409,
                "COURSE_HIDDEN");
        assertThat(count("SELECT count(*) FROM deadline_reminders WHERE course_id = ? AND title = 'Due'", course))
                .isEqualTo(1);
        assertThat(call(delete(reminders + "/{r}", course, reminder), owner).getStatus()).isEqualTo(204);
    }

    // ------------------------------------------------------------------ reminders and discussions

    @Test
    void aDeadlineCloserThanTheScanIntervalIsRefused() throws Exception {
        UUID owner = seedUser();
        UUID course = course(owner);
        String soon = Instant.now().plus(30, ChronoUnit.MINUTES).toString();

        assertProblem(call(json(post("/api/v1/instructor/courses/{c}/deadline-reminders", course),
                "{\"title\":\"Soon\",\"dueAt\":\"" + soon + "\"}"), owner), 400, "DEADLINE_TOO_SOON");
    }

    @Test
    void aReplyRacingTheRemovalOfItsRootNeverStaysVisible() throws Exception {
        UUID owner = seedUser();
        UUID course = course(owner);
        UUID lesson = lesson(section(course));
        UUID learner = seedUser();
        enrol(learner, course);
        UUID root = comment(course, lesson, owner, null);

        CompletableFuture<MockHttpServletResponse> reply = new TransactionTemplate(transactionManager)
                .execute(status -> {
                    // The removal of the root in progress: its row is changed and not yet committed.
                    jdbc.update("UPDATE comments SET status = 'REMOVED', removed_at = now() WHERE id = ?", root);
                    CompletableFuture<MockHttpServletResponse> other = inBackground(() -> call(json(
                            post("/api/v1/lessons/{l}/discussion", lesson),
                            "{\"content\":\"late\",\"parentCommentId\":\"" + root + "\"}"), learner));
                    awaitBlockedOrDone(other);
                    return other;
                });

        assertProblem(reply.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS), 400, "VALIDATION_ERROR");
        assertThat(count("SELECT count(*) FROM comments WHERE parent_id = ? AND status = 'VISIBLE'", root)).isZero();
    }

    private interface HttpCall {
        MockHttpServletResponse run() throws Exception;
    }

    private static CompletableFuture<MockHttpServletResponse> inBackground(HttpCall request) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return request.run();
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
        });
    }

    /** Returns when the other request finished, or when some session of this database is waiting for a row lock. */
    private void awaitBlockedOrDone(CompletableFuture<?> other) {
        await().atMost(TIMEOUT).until(() -> other.isDone() || count("SELECT count(*) FROM pg_stat_activity "
                + "WHERE datname = current_database() AND wait_event_type = 'Lock'") > 0);
    }
}
