package com.project.online_platform.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Callable;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.project.online_platform.support.HttpPostgresTestBase;

/**
 * Shared HTTP helpers of the Assessment PostgreSQL tests. Concrete subclasses must carry {@code @AutoConfigureMockMvc}
 * themselves (see {@link HttpPostgresTestBase}) so that they all reuse one cached Spring context.
 */
abstract class AssessmentHttpTestBase extends HttpPostgresTestBase {

    /** Status and body of one HTTP call, so concurrent tasks can hand them back to the test thread. */
    record Reply(int status, String body) {
        String code() {
            return JsonPath.read(body, "$.code");
        }

        <T> T at(String path) {
            return JsonPath.read(body, path);
        }
    }

    /** One GRADED quiz with an enrolled student; the questions are added by the test. */
    record Quiz(UUID owner, UUID student, UUID course, UUID assessment) {
    }

    Quiz seedGradedQuiz() {
        UUID owner = seedUser();
        UUID student = seedUser();
        UUID course = seedCourse(owner);
        enrol(student, course);
        return new Quiz(owner, student, course, seedAssessment(course, owner, "GRADED", 3, 30));
    }

    Reply call(MockHttpServletRequestBuilder request, UUID caller) throws Exception {
        var response = mvc.perform(request.header(HttpHeaders.AUTHORIZATION, bearer(caller))).andReturn().getResponse();
        return new Reply(response.getStatus(), response.getContentAsString());
    }

    Reply start(UUID assessment, UUID student) throws Exception {
        return call(post("/api/v1/assessments/{id}/attempts", assessment), student);
    }

    Reply resume(UUID attempt, UUID student) throws Exception {
        return call(get("/api/v1/attempts/{id}", attempt), student);
    }

    Reply submit(UUID attempt, UUID student, String answersJson) throws Exception {
        return call(post("/api/v1/attempts/{id}/submit", attempt).contentType(MediaType.APPLICATION_JSON)
                .content("{\"answers\":" + answersJson + "}"), student);
    }

    Reply autosave(UUID attempt, UUID student, int revision, String answersJson) throws Exception {
        return call(put("/api/v1/attempts/{id}/answers", attempt).contentType(MediaType.APPLICATION_JSON)
                .content("{\"revision\":" + revision + ",\"answers\":" + answersJson + "}"), student);
    }

    static String answers(Object... questionAndText) {
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < questionAndText.length; i += 2) {
            json.append(i == 0 ? "" : ",").append("{\"questionId\":\"").append(questionAndText[i])
                    .append("\",\"answerText\":\"").append(questionAndText[i + 1]).append("\"}");
        }
        return json.append("]").toString();
    }

    /** An IN_PROGRESS attempt whose deadline passed {@code secondsAgo} seconds ago (-1 means no deadline). */
    UUID seedOpenAttempt(UUID assessment, UUID student, long deadlineSecondsAgo) {
        UUID attempt = UUID.randomUUID();
        Timestamp deadline = deadlineSecondsAgo < 0 ? null
                : Timestamp.from(Instant.now().minusSeconds(deadlineSecondsAgo));
        jdbc.update("INSERT INTO assessment_attempts (id, assessment_id, student_id, status, started_at, deadline_at) "
                + "VALUES (?, ?, ?, 'IN_PROGRESS', now() - interval '2 hours', ?)", attempt, assessment, student,
                deadline);
        return attempt;
    }

    <T> T unchecked(Callable<T> task) {
        try {
            return task.call();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Locks the row and keeps it locked until {@code connection} commits or rolls back. */
    static void lock(Connection connection, String sql, UUID id) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, id);
            statement.executeQuery().close();
        }
    }

    /** Waits until at least {@code waiters} database sessions are stopped by a lock (no guessing with sleeps). */
    void awaitLockWaiters(int waiters) throws InterruptedException {
        long end = System.nanoTime() + TIMEOUT.toNanos();
        while (count("SELECT count(*) FROM pg_stat_activity WHERE datname = current_database() "
                + "AND wait_event_type = 'Lock'") < waiters) {
            assertThat(System.nanoTime()).as("%s request(s) never reached the lock", waiters).isLessThan(end);
            Thread.sleep(20);
        }
    }
}
