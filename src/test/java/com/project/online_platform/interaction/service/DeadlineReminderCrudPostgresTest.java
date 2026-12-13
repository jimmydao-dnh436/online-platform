package com.project.online_platform.interaction.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.project.online_platform.support.HttpPostgresTestBase;

/** List, edit and delete of deadline reminders over HTTP and PostgreSQL: owner only, and only before they are sent. */
@AutoConfigureMockMvc
class DeadlineReminderCrudPostgresTest extends HttpPostgresTestBase {

    private static final String BASE = "/api/v1/instructor/courses/{c}/deadline-reminders";

    private MockHttpServletResponse call(MockHttpServletRequestBuilder req, UUID caller) throws Exception {
        return mvc.perform(req.header(HttpHeaders.AUTHORIZATION, bearer(caller))).andReturn().getResponse();
    }

    private static String inDays(int days) {
        return Instant.now().plus(days, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString();
    }

    private UUID create(UUID owner, UUID course, String title, int days) throws Exception {
        MockHttpServletResponse r = call(post(BASE, course).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"" + title + "\",\"dueAt\":\"" + inDays(days) + "\"}"), owner);
        assertThat(r.getStatus()).isEqualTo(201);
        return UUID.fromString(JsonPath.read(r.getContentAsString(), "$.id"));
    }

    private MockHttpServletResponse patchBody(UUID caller, UUID course, UUID id, String body) throws Exception {
        return call(patch(BASE + "/{id}", course, id).contentType(MediaType.APPLICATION_JSON).content(body), caller);
    }

    private static String code(MockHttpServletResponse r) throws Exception {
        return JsonPath.read(r.getContentAsString(), "$.code");
    }

    @Test
    void theOwnerListsRemindersNewestDueFirstWithPaging() throws Exception {
        UUID owner = seedUser();
        UUID course = seedCourse(owner);
        UUID soon = create(owner, course, "Soon", 2);
        UUID later = create(owner, course, "Later", 9);

        MockHttpServletResponse r = call(get(BASE, course).param("size", "1"), owner);

        assertThat(r.getStatus()).isEqualTo(200);
        assertThat(JsonPath.<String>read(r.getContentAsString(), "$.content[0].id")).isEqualTo(later.toString());
        assertThat(JsonPath.<Integer>read(r.getContentAsString(), "$.page.totalElements")).isEqualTo(2);
        assertThat(JsonPath.<String>read(call(get(BASE, course).param("size", "1").param("page", "1"), owner)
                .getContentAsString(), "$.content[0].id")).isEqualTo(soon.toString());
    }

    @Test
    void onlyTheOwnerMayUseTheEndpoints() throws Exception {
        UUID owner = seedUser();
        UUID course = seedCourse(owner);
        UUID id = create(owner, course, "Quiz", 3);
        UUID assistant = seedUser();
        addAssistant(course, assistant, owner, false);
        UUID learner = seedUser();
        enrol(learner, course);

        for (UUID caller : new UUID[] { assistant, learner, seedUser() }) {
            assertThat(call(get(BASE, course), caller).getStatus()).isEqualTo(403);
            assertThat(patchBody(caller, course, id, "{\"title\":\"x\"}").getStatus()).isEqualTo(403);
            assertThat(call(delete(BASE + "/{id}", course, id), caller).getStatus()).isEqualTo(403);
        }
        assertThat(count("SELECT count(*) FROM deadline_reminders WHERE id = ? AND title = 'Quiz'", id)).isEqualTo(1);
    }

    @Test
    void anUnsentReminderCanBeRenamedAndMovedAndAbsentFieldsAreKept() throws Exception {
        UUID owner = seedUser();
        UUID course = seedCourse(owner);
        UUID id = create(owner, course, "Old title", 3);
        String newDue = inDays(10);

        MockHttpServletResponse renamed = patchBody(owner, course, id, "{\"title\":\"  New title \"}");
        MockHttpServletResponse moved = patchBody(owner, course, id, "{\"dueAt\":\"" + newDue + "\"}");

        assertThat(renamed.getStatus()).isEqualTo(200);
        assertThat(JsonPath.<String>read(renamed.getContentAsString(), "$.title")).isEqualTo("New title");
        assertThat(JsonPath.<String>read(moved.getContentAsString(), "$.title")).isEqualTo("New title");
        assertThat(Instant.parse(JsonPath.read(moved.getContentAsString(), "$.dueAt"))).isEqualTo(Instant.parse(newDue));
    }

    @Test
    void aPastDueDateOrBlankTitleIsRefusedAndNothingChanges() throws Exception {
        UUID owner = seedUser();
        UUID course = seedCourse(owner);
        UUID id = create(owner, course, "Keep", 3);

        MockHttpServletResponse past = patchBody(owner, course, id, "{\"dueAt\":\"" + inDays(-1) + "\"}");
        MockHttpServletResponse blank = patchBody(owner, course, id, "{\"title\":\"   \"}");

        assertThat(past.getStatus()).isEqualTo(400);
        assertThat(code(past)).isEqualTo("VALIDATION_ERROR");
        assertThat(blank.getStatus()).isEqualTo(400);
        assertThat(count("SELECT count(*) FROM deadline_reminders WHERE id = ? AND title = 'Keep'", id)).isEqualTo(1);
    }

    @Test
    void aSentReminderCannotBeEditedOrDeleted() throws Exception {
        UUID owner = seedUser();
        UUID course = seedCourse(owner);
        UUID id = create(owner, course, "Sent", 1);
        jdbc.update("UPDATE deadline_reminders SET reminded_at = now() WHERE id = ?", id);

        MockHttpServletResponse edit = patchBody(owner, course, id, "{\"title\":\"Changed\"}");
        MockHttpServletResponse remove = call(delete(BASE + "/{id}", course, id), owner);

        assertThat(edit.getStatus()).isEqualTo(409);
        assertThat(code(edit)).isEqualTo("DEADLINE_REMINDER_ALREADY_SENT");
        assertThat(remove.getStatus()).isEqualTo(409);
        assertThat(count("SELECT count(*) FROM deadline_reminders WHERE id = ? AND title = 'Sent'", id)).isEqualTo(1);
    }

    @Test
    void anUnsentReminderIsDeletedAndAReminderOfAnotherCourseIsNotFound() throws Exception {
        UUID owner = seedUser();
        UUID course = seedCourse(owner);
        UUID otherCourse = seedCourse(owner);
        UUID id = create(owner, course, "Gone", 3);

        assertThat(call(delete(BASE + "/{id}", otherCourse, id), owner).getStatus()).isEqualTo(404);
        assertThat(patchBody(owner, otherCourse, id, "{\"title\":\"x\"}").getStatus()).isEqualTo(404);
        assertThat(call(delete(BASE + "/{id}", course, id), owner).getStatus()).isEqualTo(204);
        assertThat(count("SELECT count(*) FROM deadline_reminders WHERE id = ?", id)).isZero();
        assertThat(call(delete(BASE + "/{id}", course, id), owner).getStatus()).isEqualTo(404);
    }
}
