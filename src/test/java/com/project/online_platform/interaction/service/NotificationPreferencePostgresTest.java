package com.project.online_platform.interaction.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.project.online_platform.support.ConcurrentRunner;
import com.project.online_platform.support.ConcurrentRunner.Outcome;
import com.project.online_platform.support.HttpPostgresTestBase;

/** FR-INT-10 on PostgreSQL: defaults without a row, atomic partial upsert, and switched-off types create nothing. */
@AutoConfigureMockMvc
class NotificationPreferencePostgresTest extends HttpPostgresTestBase {

    private static final String URL = "/api/v1/notification-preferences";

    @Autowired
    private DeadlineReminderService deadlineReminders;

    private final List<UUID> users = new ArrayList<>();

    @AfterEach
    void removeRows() {
        users.forEach(u -> {
            jdbc.update("DELETE FROM notification_preferences WHERE user_id = ?", u);
            jdbc.update("DELETE FROM notifications WHERE user_id = ?", u);
            jdbc.update("DELETE FROM course_announcements WHERE author_id = ?", u); // no cascade from the course
        });
    }

    private UUID user() {
        UUID id = seedUser();
        users.add(id);
        return id;
    }

    private MockHttpServletResponse call(MockHttpServletRequestBuilder req, UUID caller) throws Exception {
        return mvc.perform(req.header(HttpHeaders.AUTHORIZATION, bearer(caller))).andReturn().getResponse();
    }

    private MockHttpServletResponse patchPrefs(UUID caller, String body) throws Exception {
        return call(patch(URL).contentType(MediaType.APPLICATION_JSON).content(body), caller);
    }

    private int rows(UUID user) {
        return count("SELECT count(*) FROM notification_preferences WHERE user_id = ?", user);
    }

    private int notifications(UUID user, String type) {
        return count("SELECT count(*) FROM notifications WHERE user_id = ? AND type = ?", user, type);
    }

    @Test
    void readingWithoutARowReturnsTheDefaultsAndInsertsNothing() throws Exception {
        UUID user = user();

        String body = call(get(URL), user).getContentAsString();

        assertThat(JsonPath.<Boolean>read(body, "$.deadlineReminders")).isTrue();
        assertThat(JsonPath.<Boolean>read(body, "$.courseAnnouncements")).isTrue();
        assertThat(JsonPath.<Boolean>read(body, "$.emailEnabled")).isFalse();
        assertThat(rows(user)).isZero();
    }

    @Test
    void aPartialPatchCreatesTheRowAndAbsentFieldsKeepTheirValue() throws Exception {
        UUID user = user();

        MockHttpServletResponse first = patchPrefs(user, "{\"emailEnabled\":true}");
        MockHttpServletResponse second = patchPrefs(user, "{\"deadlineReminders\":false,\"courseAnnouncements\":null}");

        assertThat(first.getStatus()).isEqualTo(200);
        String body = second.getContentAsString();
        assertThat(JsonPath.<Boolean>read(body, "$.emailEnabled")).isTrue();       // kept from the first patch
        assertThat(JsonPath.<Boolean>read(body, "$.deadlineReminders")).isFalse(); // changed
        assertThat(JsonPath.<Boolean>read(body, "$.courseAnnouncements")).isTrue(); // null keeps the default
        assertThat(rows(user)).isEqualTo(1);
        assertThat(JsonPath.<Boolean>read(call(get(URL), user).getContentAsString(), "$.deadlineReminders")).isFalse();
    }

    @Test
    void twoFirstPatchesAtTheSameTimeBothSucceedAndStoreOneRow() {
        UUID user = user();

        List<Outcome<Integer>> outcomes = ConcurrentRunner.run(List.of(
                () -> patchPrefs(user, "{\"deadlineReminders\":false}").getStatus(),
                () -> patchPrefs(user, "{\"emailEnabled\":true}").getStatus()), Duration.ofSeconds(30));

        outcomes.forEach(o -> assertThat(o.succeeded()).as("patch: %s", o.error()).isTrue());
        assertThat(outcomes).allSatisfy(o -> assertThat(o.value()).isEqualTo(200));
        assertThat(rows(user)).isEqualTo(1);
        // Each patch only touched its own field, so both changes survive whichever one ran first.
        assertThat(count("SELECT count(*) FROM notification_preferences WHERE user_id = ? AND NOT deadline_reminders "
                + "AND email_enabled", user)).isEqualTo(1);
    }

    @Test
    void aUserOnlyChangesTheirOwnPreferencesAndAGuestGets401() throws Exception {
        UUID mine = user();
        UUID other = user();

        patchPrefs(mine, "{\"courseAnnouncements\":false}");

        assertThat(rows(other)).isZero();
        assertThat(JsonPath.<Boolean>read(call(get(URL), other).getContentAsString(), "$.courseAnnouncements")).isTrue();
        assertThat(mvc.perform(get(URL)).andReturn().getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void aLearnerWhoSwitchedAnnouncementsOffReceivesNone() throws Exception {
        UUID owner = user();
        UUID course = seedCourse(owner);
        UUID muted = user();
        UUID listening = user();
        enrol(muted, course);
        enrol(listening, course);
        patchPrefs(muted, "{\"courseAnnouncements\":false}");

        MockHttpServletResponse r = call(post("/api/v1/instructor/courses/{c}/announcements", course)
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Hello\",\"content\":\"Room B2\"}"), owner);

        assertThat(r.getStatus()).isEqualTo(201);
        assertThat(notifications(muted, "COURSE_ANNOUNCEMENT")).isZero();
        assertThat(notifications(listening, "COURSE_ANNOUNCEMENT")).isEqualTo(1);
    }

    @Test
    void aLearnerWhoSwitchedDeadlineRemindersOffReceivesNoneButTheOthersDo() throws Exception {
        UUID owner = user();
        UUID course = seedCourse(owner);
        UUID muted = user();
        UUID listening = user();
        enrol(muted, course);
        enrol(listening, course);
        patchPrefs(muted, "{\"deadlineReminders\":false}");
        jdbc.update("INSERT INTO deadline_reminders (id, course_id, created_by, title, due_at, created_at) "
                + "VALUES (?, ?, ?, 'Final', now() + interval '2 hours', now())", UUID.randomUUID(), course, owner);

        deadlineReminders.scan();

        assertThat(notifications(muted, "DEADLINE_REMINDER")).isZero();
        assertThat(notifications(listening, "DEADLINE_REMINDER")).isEqualTo(1);
        // Switching one type off leaves the other type on.
        assertThat(JsonPath.<Boolean>read(call(get(URL), muted).getContentAsString(), "$.courseAnnouncements")).isTrue();
    }
}
