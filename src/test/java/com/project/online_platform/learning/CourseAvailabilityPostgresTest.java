package com.project.online_platform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.project.online_platform.support.HttpPostgresTestBase;

/**
 * An enrolled learner of a course that is no longer PUBLISHED can see its state but not read lessons or write
 * progress, over the real HTTP layer and PostgreSQL. Offline sync answers REJECTED for that course without storing a
 * receipt, so the same operation is applied once the course is restored.
 */
@AutoConfigureMockMvc
class CourseAvailabilityPostgresTest extends HttpPostgresTestBase {

    private record Fixture(UUID learner, UUID course, UUID lesson) {
    }

    private Fixture enrolledLearner() {
        UUID owner = seedUser();
        UUID learner = seedUser();
        UUID course = seedCourse(owner);
        UUID section = UUID.randomUUID();
        jdbc.update("INSERT INTO sections (id, course_id, title, position) VALUES (?, ?, 'Chapter', 1)", section, course);
        UUID lesson = UUID.randomUUID();
        jdbc.update("INSERT INTO lessons (id, id_section, title, content_type, content, position) "
                + "VALUES (?, ?, 'Text', 'TEXT', 'secret-lesson-body', 1)", lesson, section);
        enrol(learner, course);
        return new Fixture(learner, course, lesson);
    }

    private void setStatus(UUID course, String status) {
        jdbc.update("UPDATE courses SET status = ?, updated_at = ? WHERE id = ?", status, OffsetDateTime.now(), course);
    }

    private MockHttpServletResponse call(MockHttpServletRequestBuilder req, UUID learner) throws Exception {
        return mvc.perform(req.header(HttpHeaders.AUTHORIZATION, bearer(learner))).andReturn().getResponse();
    }

    private MockHttpServletResponse sync(Fixture f, UUID operationId) throws Exception {
        String body = "{\"operations\":[{\"operationId\":\"" + operationId + "\",\"type\":\"COMPLETE_LESSON\","
                + "\"courseId\":\"" + f.course() + "\",\"lessonId\":\"" + f.lesson() + "\","
                + "\"recordedAt\":\"2026-01-01T00:00:00Z\"}]}";
        return call(post("/api/v1/learning/sync").contentType(MediaType.APPLICATION_JSON).content(body), f.learner());
    }

    private void assertNotAvailable(MockHttpServletResponse r) throws Exception {
        assertThat(r.getStatus()).isEqualTo(403);
        assertThat(JsonPath.<String>read(r.getContentAsString(), "$.code")).isEqualTo("COURSE_NOT_AVAILABLE");
        assertThat(r.getContentAsString()).doesNotContain("secret-lesson-body");
    }

    @Test
    void aHiddenOrDraftCourseRefusesLessonReadsAndProgressWritesButKeepsTheStateScreens() throws Exception {
        Fixture f = enrolledLearner();
        String lessonPath = "/api/v1/learning/courses/{c}/lessons/{l}";
        for (String status : new String[] { "HIDDEN", "DRAFT" }) {
            setStatus(f.course(), status);

            assertNotAvailable(call(get(lessonPath, f.course(), f.lesson()), f.learner()));
            assertNotAvailable(call(put(lessonPath + "/position", f.course(), f.lesson())
                    .contentType(MediaType.APPLICATION_JSON).content("{\"positionSeconds\":5}"), f.learner()));
            assertNotAvailable(call(post(lessonPath + "/complete", f.course(), f.lesson()), f.learner()));
            for (String path : new String[] { "outline", "progress", "resume" }) {
                assertThat(call(get("/api/v1/learning/courses/{c}/" + path, f.course()), f.learner()).getStatus())
                        .as("%s of a %s course", path, status).isEqualTo(200);
            }
        }
        assertThat(count("SELECT count(*) FROM lesson_progress WHERE lesson_id = ?", f.lesson())).isZero();
    }

    @Test
    void aRestoredCourseCanBeStudiedAgain() throws Exception {
        Fixture f = enrolledLearner();
        setStatus(f.course(), "HIDDEN");
        assertNotAvailable(call(get("/api/v1/learning/courses/{c}/lessons/{l}", f.course(), f.lesson()), f.learner()));

        setStatus(f.course(), "PUBLISHED");

        MockHttpServletResponse r = call(post("/api/v1/learning/courses/{c}/lessons/{l}/complete", f.course(),
                f.lesson()), f.learner());
        assertThat(r.getStatus()).isEqualTo(200);
        assertThat(count("SELECT count(*) FROM lesson_progress WHERE lesson_id = ?", f.lesson())).isEqualTo(1);
    }

    @Test
    void syncRejectsTheOperationOfAHiddenCourseWithoutAReceiptAndAppliesItAfterTheRestore() throws Exception {
        Fixture f = enrolledLearner();
        UUID operationId = UUID.randomUUID();
        setStatus(f.course(), "HIDDEN");

        MockHttpServletResponse hidden = sync(f, operationId);

        assertThat(hidden.getStatus()).isEqualTo(200);
        assertThat(JsonPath.<String>read(hidden.getContentAsString(), "$.results[0].status")).isEqualTo("REJECTED");
        assertThat(JsonPath.<String>read(hidden.getContentAsString(), "$.results[0].code"))
                .isEqualTo("COURSE_NOT_AVAILABLE");
        // A receipt would turn the later resend into a DUPLICATE of the rejection and lose the learner's work.
        assertThat(count("SELECT count(*) FROM sync_operations WHERE operation_id = ?", operationId)).isZero();

        setStatus(f.course(), "PUBLISHED");

        MockHttpServletResponse restored = sync(f, operationId);
        assertThat(JsonPath.<String>read(restored.getContentAsString(), "$.results[0].status")).isEqualTo("APPLIED");
        assertThat(count("SELECT count(*) FROM lesson_progress WHERE lesson_id = ?", f.lesson())).isEqualTo(1);
        jdbc.update("DELETE FROM sync_operations WHERE operation_id = ?", operationId);
    }

    @Test
    void aSecondOperationOfAnotherCourseInTheSameBatchIsNotRolledBack() throws Exception {
        Fixture hidden = enrolledLearner();
        setStatus(hidden.course(), "HIDDEN");
        UUID owner = seedUser();
        UUID openCourse = seedCourse(owner);
        UUID section = UUID.randomUUID();
        jdbc.update("INSERT INTO sections (id, course_id, title, position) VALUES (?, ?, 'Chapter', 1)", section, openCourse);
        UUID openLesson = UUID.randomUUID();
        jdbc.update("INSERT INTO lessons (id, id_section, title, content_type, position) VALUES (?, ?, 'T', 'TEXT', 1)",
                openLesson, section);
        enrol(hidden.learner(), openCourse);
        UUID hiddenOp = UUID.randomUUID();
        UUID openOp = UUID.randomUUID();
        String body = "{\"operations\":["
                + op(hiddenOp, hidden.course(), hidden.lesson()) + "," + op(openOp, openCourse, openLesson) + "]}";

        MockHttpServletResponse r = call(post("/api/v1/learning/sync").contentType(MediaType.APPLICATION_JSON)
                .content(body), hidden.learner());

        assertThat(JsonPath.<String>read(r.getContentAsString(), "$.results[0].code")).isEqualTo("COURSE_NOT_AVAILABLE");
        assertThat(JsonPath.<String>read(r.getContentAsString(), "$.results[1].status")).isEqualTo("APPLIED");
        jdbc.update("DELETE FROM sync_operations WHERE operation_id = ?", openOp);
    }

    private static String op(UUID operationId, UUID course, UUID lesson) {
        return "{\"operationId\":\"" + operationId + "\",\"type\":\"COMPLETE_LESSON\",\"courseId\":\"" + course
                + "\",\"lessonId\":\"" + lesson + "\",\"recordedAt\":\"2026-01-01T00:00:00Z\"}";
    }
}
