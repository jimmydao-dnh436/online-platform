package com.project.online_platform.interaction.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;

import com.project.online_platform.support.HttpPostgresTestBase;

/**
 * Comment removal over HTTP and PostgreSQL: the owner and the teaching assistants (INSTRUCTOR, permission
 * discussion:moderate) of the course may remove anybody's comment; a learner or a stranger may remove only their own.
 */
@AutoConfigureMockMvc
class AssistantModerationPostgresTest extends HttpPostgresTestBase {

    private final List<UUID> usedUsers = new ArrayList<>();
    private final List<UUID> usedCourses = new ArrayList<>();

    /** Runs before the base class clean-up: comments reference lessons and courses without a cascade. */
    @AfterEach
    void removeComments() {
        usedCourses.forEach(c -> jdbc.update("DELETE FROM comments WHERE course_id = ?", c));
        usedUsers.forEach(u -> jdbc.update("DELETE FROM notifications WHERE user_id = ?", u));
    }

    private record Fixture(UUID owner, UUID assistant, UUID learner, UUID course, UUID lesson) {
    }

    private Fixture fixture() {
        UUID owner = seedUser();
        UUID assistant = seedUser();
        UUID learner = seedUser();
        UUID course = seedCourse(owner);
        addAssistant(course, assistant, owner, false);
        enrol(learner, course);
        UUID section = UUID.randomUUID();
        jdbc.update("INSERT INTO sections (id, course_id, title, position) VALUES (?, ?, 'S', 1)", section, course);
        UUID lesson = UUID.randomUUID();
        jdbc.update("INSERT INTO lessons (id, id_section, title, content_type, position) VALUES (?, ?, 'L', 'TEXT', 1)",
                lesson, section);
        usedUsers.addAll(List.of(owner, assistant, learner));
        usedCourses.add(course);
        return new Fixture(owner, assistant, learner, course, lesson);
    }

    private UUID comment(Fixture f, UUID author) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO comments (id, lesson_id, course_id, author_id, content, status, created_at, updated_at) "
                + "VALUES (?, ?, ?, ?, 'hello', 'VISIBLE', now(), now())", id, f.lesson(), f.course(), author);
        return id;
    }

    private int remove(UUID caller, UUID comment) throws Exception {
        return mvc.perform(delete("/api/v1/comments/{id}", comment).header(HttpHeaders.AUTHORIZATION, bearer(caller)))
                .andReturn().getResponse().getStatus();
    }

    private String statusOf(UUID comment) {
        return jdbc.queryForObject("SELECT status FROM comments WHERE id = ?", String.class, comment);
    }

    @Test
    void aTeachingAssistantRemovesALearnersCommentAndTheLearnerIsNotified() throws Exception {
        Fixture f = fixture();
        UUID comment = comment(f, f.learner());

        assertThat(remove(f.assistant(), comment)).isEqualTo(204);

        assertThat(statusOf(comment)).isEqualTo("REMOVED");
        assertThat(count("SELECT count(*) FROM notifications WHERE user_id = ? AND type = 'COMMENT_REMOVED'",
                f.learner())).isEqualTo(1);
    }

    @Test
    void theOwnerStillRemovesAnyComment() throws Exception {
        Fixture f = fixture();
        UUID comment = comment(f, f.learner());

        assertThat(remove(f.owner(), comment)).isEqualTo(204);
        assertThat(statusOf(comment)).isEqualTo("REMOVED");
    }

    @Test
    void aLearnerCannotRemoveAnotherLearnersCommentButCanRemoveTheirOwn() throws Exception {
        Fixture f = fixture();
        UUID other = seedUser();
        usedUsers.add(other);
        enrol(other, f.course());
        UUID othersComment = comment(f, other);
        UUID ownComment = comment(f, f.learner());

        assertThat(remove(f.learner(), othersComment)).isEqualTo(403);
        assertThat(statusOf(othersComment)).isEqualTo("VISIBLE");
        assertThat(remove(f.learner(), ownComment)).isEqualTo(204);
    }

    @Test
    void anAssistantOfAnotherCourseCannotModerateThisOne() throws Exception {
        Fixture f = fixture();
        Fixture elsewhere = fixture();
        UUID comment = comment(f, f.learner());

        assertThat(remove(elsewhere.assistant(), comment)).isEqualTo(403);
        assertThat(statusOf(comment)).isEqualTo("VISIBLE");
    }

    @Test
    void anAssistantRemovesTheirOwnCommentWithoutAModerationNotice() throws Exception {
        Fixture f = fixture();
        UUID comment = comment(f, f.assistant());

        assertThat(remove(f.assistant(), comment)).isEqualTo(204);
        assertThat(count("SELECT count(*) FROM notifications WHERE user_id = ?", f.assistant())).isZero();
    }
}
