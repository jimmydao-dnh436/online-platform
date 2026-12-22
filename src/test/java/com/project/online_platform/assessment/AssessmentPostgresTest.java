package com.project.online_platform.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Autowired;

import com.jayway.jsonpath.JsonPath;
import com.project.online_platform.support.ConcurrentRunner;
import com.project.online_platform.support.ConcurrentRunner.Outcome;
import com.project.online_platform.support.HttpPostgresTestBase;

/**
 * Real PostgreSQL behind the real HTTP layer for the Assessment module: what the mock-based service tests cannot
 * show, namely that the row lock on the assessment, the optimistic version of the attempt and the unique keys really
 * keep two simultaneous requests from producing two attempts, two scorings or a silently lost grade.
 * <p>
 * Where a test needs a competitor that is provably in the middle of its work, a separate transaction holds the row
 * lock for it, so the order of events is fixed without sleeps.
 */
@AutoConfigureMockMvc
class AssessmentPostgresTest extends HttpPostgresTestBase {

    @Autowired
    private PlatformTransactionManager transactionManager;

    /** Status and body of one HTTP call, so concurrent tasks can return them to the test thread. */
    private record Reply(int status, String body) {
        String code() {
            return JsonPath.read(body, "$.code");
        }

        String text(String path) {
            return JsonPath.read(body, path);
        }
    }

    private Reply call(MockHttpServletRequestBuilder request, UUID caller) throws Exception {
        var response = mvc.perform(request.header(HttpHeaders.AUTHORIZATION, bearer(caller))).andReturn().getResponse();
        return new Reply(response.getStatus(), response.getContentAsString());
    }

    private Reply start(UUID assessment, UUID student) throws Exception {
        return call(post("/api/v1/assessments/{id}/attempts", assessment), student);
    }

    private Reply submit(UUID attempt, UUID student, String answersJson) throws Exception {
        return call(post("/api/v1/attempts/{id}/submit", attempt).contentType(MediaType.APPLICATION_JSON)
                .content("{\"answers\":" + answersJson + "}"), student);
    }

    private Reply grade(UUID attempt, UUID grader, UUID question, String points) throws Exception {
        return call(put("/api/v1/attempts/{id}/grade", attempt).contentType(MediaType.APPLICATION_JSON)
                .content("{\"grades\":[{\"questionId\":\"" + question + "\",\"earnedPoints\":" + points
                        + ",\"instructorFeedback\":\"by " + points + "\"}]}"), grader);
    }

    private static String answer(UUID question, String text) {
        return "[{\"questionId\":\"" + question + "\",\"answerText\":\"" + text + "\"}]";
    }

    // ------------------------------------------------------------------ (a) start

    @Test
    void twoSimultaneousStartsWithOneAllowedAttemptCreateOneAttemptAndBothReceiveIt() {
        UUID owner = seedUser();
        UUID student = seedUser();
        UUID course = seedCourse(owner);
        enrol(student, course);
        UUID assessment = seedAssessment(course, owner, "GRADED", 1, null);
        seedQuestion(assessment, 1, "MULTIPLE_CHOICE", "A", "2.00");

        List<Outcome<Reply>> outcomes = ConcurrentRunner.repeat(2, () -> start(assessment, student), TIMEOUT);

        // The assessment row is locked first, so the second start finds the first one's in-progress attempt and
        // returns it (resume) instead of counting it as a second attempt against the limit of one.
        outcomes.forEach(o -> assertThat(o.succeeded()).as("start: %s", o.error()).isTrue());
        // One call created the attempt (201); the other one found it and resumed it (200).
        assertThat(outcomes.stream().map(o -> o.value().status()).sorted().toList()).containsExactly(200, 201);
        assertThat(outcomes.get(0).value().text("$.attemptId")).isEqualTo(outcomes.get(1).value().text("$.attemptId"));
        assertThat(count("SELECT count(*) FROM assessment_attempts WHERE assessment_id = ? AND student_id = ?",
                assessment, student)).isEqualTo(1);
    }

    @Test
    void aStartAfterTheOnlyAttemptWasSubmittedIsRefusedAndStoresNoSecondAttempt() throws Exception {
        UUID owner = seedUser();
        UUID student = seedUser();
        UUID course = seedCourse(owner);
        enrol(student, course);
        UUID assessment = seedAssessment(course, owner, "GRADED", 1, null);
        UUID question = seedQuestion(assessment, 1, "MULTIPLE_CHOICE", "A", "2.00");

        Reply first = start(assessment, student);
        assertThat(submit(UUID.fromString(first.text("$.attemptId")), student, answer(question, "A")).status())
                .isEqualTo(200);

        // Documented behaviour: the limit is reported as 403 MAX_ATTEMPTS_EXCEEDED (not 409).
        Reply second = start(assessment, student);
        assertThat(second.status()).isEqualTo(403);
        assertThat(second.code()).isEqualTo("MAX_ATTEMPTS_EXCEEDED");
        assertThat(count("SELECT count(*) FROM assessment_attempts WHERE assessment_id = ? AND student_id = ?",
                assessment, student)).isEqualTo(1);
    }

    // ------------------------------------------------------------------ (b) submit

    @Test
    void twoSimultaneousSubmitsOfOneAttemptScoreItOnceAndStoreOneSetOfAnswers() throws Exception {
        UUID owner = seedUser();
        UUID student = seedUser();
        UUID course = seedCourse(owner);
        enrol(student, course);
        UUID assessment = seedAssessment(course, owner, "GRADED", 1, null);
        UUID question = seedQuestion(assessment, 1, "MULTIPLE_CHOICE", "A", "2.00");
        UUID attempt = UUID.fromString(start(assessment, student).text("$.attemptId"));

        List<Outcome<Reply>> outcomes = ConcurrentRunner.repeat(2,
                () -> submit(attempt, student, answer(question, "A")), TIMEOUT);

        outcomes.forEach(o -> assertThat(o.succeeded()).as("submit: %s", o.error()).isTrue());
        // One request wins. The other either reads the already submitted attempt (200) or loses the race on the
        // unique answer key or the attempt version (409 CONCURRENT_UPDATE); never a 500 and never a second scoring.
        assertThat(outcomes.stream().map(o -> o.value().status()).toList())
                .allSatisfy(status -> assertThat(status).isIn(200, 409));
        assertThat(outcomes.stream().filter(o -> o.value().status() == 200).count()).isGreaterThanOrEqualTo(1);
        outcomes.stream().filter(o -> o.value().status() == 409)
                .forEach(o -> assertThat(o.value().code()).isEqualTo("CONCURRENT_UPDATE"));

        assertThat(count("SELECT count(*) FROM attempt_answers WHERE attempt_id = ?", attempt)).isEqualTo(1);
        assertThat(jdbc.queryForMap("SELECT status, score FROM assessment_attempts WHERE id = ?", attempt))
                .containsEntry("status", "GRADED").containsEntry("score", new BigDecimal("2.00"));
    }

    // ------------------------------------------------------------------ (c) grade

    /** A SUBMITTED attempt of a GRADED quiz: one auto-graded question (1 point earned) and the given essays. */
    private record GradingFixture(UUID owner, UUID assistant, UUID attempt, UUID answerOfFirstEssay,
            List<UUID> essays) {
    }

    private GradingFixture seedSubmittedAttempt(int essays) {
        UUID owner = seedUser();
        UUID assistant = seedUser();
        UUID student = seedUser();
        UUID course = seedCourse(owner);
        enrol(student, course);
        addAssistant(course, assistant, owner, true);
        UUID assessment = seedAssessment(course, owner, "GRADED", 1, null);
        UUID choice = seedQuestion(assessment, 1, "MULTIPLE_CHOICE", "A", "1.00");
        List<UUID> essayQuestions = new ArrayList<>();
        for (int i = 0; i < essays; i++) {
            essayQuestions.add(seedQuestion(assessment, 2 + i, "ESSAY", null, "10.00"));
        }
        UUID attempt = UUID.randomUUID();
        jdbc.update("INSERT INTO assessment_attempts (id, assessment_id, student_id, status, score, submitted_at) "
                + "VALUES (?, ?, ?, 'SUBMITTED', 1.00, now())", attempt, assessment, student);
        jdbc.update("INSERT INTO attempt_answers (id, attempt_id, question_id, answer_text, earned_points) "
                + "VALUES (?, ?, ?, 'A', 1.00)", UUID.randomUUID(), attempt, choice);
        UUID firstEssayAnswer = null;
        for (UUID essay : essayQuestions) {
            UUID answerId = UUID.randomUUID();
            jdbc.update("INSERT INTO attempt_answers (id, attempt_id, question_id, answer_text, earned_points) "
                    + "VALUES (?, ?, ?, 'my essay', NULL)", answerId, attempt, essay);
            if (firstEssayAnswer == null) {
                firstEssayAnswer = answerId;
            }
        }
        return new GradingFixture(owner, assistant, attempt, firstEssayAnswer, essayQuestions);
    }

    /** Runs a task that throws checked exceptions inside a lambda that cannot, keeping the failure visible. */
    private static <T> T unchecked(Callable<T> task) {
        try {
            return task.call();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** What is stored must be self-consistent: the attempt score is the sum of the earned points of its answers. */
    private void assertScoreMatchesAnswers(UUID attempt) {
        BigDecimal sum = jdbc.queryForObject("SELECT coalesce(sum(earned_points), 0) FROM attempt_answers "
                + "WHERE attempt_id = ?", BigDecimal.class, attempt);
        BigDecimal score = jdbc.queryForObject("SELECT score FROM assessment_attempts WHERE id = ?",
                BigDecimal.class, attempt);
        assertThat(score).isEqualByComparingTo(sum);
    }

    @Test
    void aGraderArrivingWhileAnotherGradingTransactionIsOpenGetsConflictAndChangesNothing() throws Exception {
        GradingFixture f = seedSubmittedAttempt(2);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            // A separate transaction stands for the first grader, who is part-way through grading this attempt: it
            // holds the attempt row. The request runs on another thread, because a request made on this thread would
            // join the open transaction instead of competing with it.
            Reply second = new TransactionTemplate(transactionManager).execute(status -> {
                jdbc.queryForObject("SELECT id FROM assessment_attempts WHERE id = ? FOR NO KEY UPDATE", UUID.class,
                        f.attempt());
                return unchecked(() -> pool.submit(() -> unchecked(
                        () -> grade(f.attempt(), f.assistant(), f.essays().get(0), "7")))
                        .get(TIMEOUT.toSeconds(), TimeUnit.SECONDS));
            });

            // Refused at once (no queueing behind the first grader), with the retryable code, and nothing written.
            assertThat(second.status()).isEqualTo(409);
            assertThat(second.code()).isEqualTo("CONCURRENT_UPDATE");
            assertThat(jdbc.queryForObject("SELECT earned_points FROM attempt_answers WHERE id = ?", BigDecimal.class,
                    f.answerOfFirstEssay())).isNull();

            // Once the first grader is done the same request goes through.
            assertThat(grade(f.attempt(), f.assistant(), f.essays().get(0), "7").status()).isEqualTo(200);
            assertThat(jdbc.queryForObject("SELECT earned_points FROM attempt_answers WHERE id = ?", BigDecimal.class,
                    f.answerOfFirstEssay())).isEqualByComparingTo("7");
            assertScoreMatchesAnswers(f.attempt());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void anAccountWithoutGradingRightGetsForbiddenAndNotConflictWhileTheAttemptRowIsLocked() throws Exception {
        GradingFixture f = seedSubmittedAttempt(1);
        UUID stranger = seedUser();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            // The first (legitimate) grader holds the attempt row. A caller with no right to grade is refused on
            // permission before any lock is requested, so it answers 403 and can never be the one that makes a
            // legitimate grader fail; the legitimate second grader still gets 409.
            List<Reply> replies = new TransactionTemplate(transactionManager).execute(status -> {
                jdbc.queryForObject("SELECT id FROM assessment_attempts WHERE id = ? FOR NO KEY UPDATE", UUID.class,
                        f.attempt());
                Reply refused = unchecked(() -> pool.submit(() -> unchecked(
                        () -> grade(f.attempt(), stranger, f.essays().get(0), "7")))
                        .get(TIMEOUT.toSeconds(), TimeUnit.SECONDS));
                Reply conflict = unchecked(() -> pool.submit(() -> unchecked(
                        () -> grade(f.attempt(), f.assistant(), f.essays().get(0), "7")))
                        .get(TIMEOUT.toSeconds(), TimeUnit.SECONDS));
                return List.of(refused, conflict);
            });

            assertThat(replies.get(0).status()).isEqualTo(403);
            assertThat(replies.get(0).code()).isEqualTo("ASSESSMENT_FORBIDDEN");
            assertThat(replies.get(1).status()).isEqualTo(409);
            assertThat(replies.get(1).code()).isEqualTo("CONCURRENT_UPDATE");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void twoGradersStartingTogetherNeverFailWithAServerErrorAndLeaveAConsistentScore() {
        // Whatever the interleaving: either they run one after the other (two 200) or they overlap and the later one
        // is told to retry (409). A deadlock between the two would surface as a 500 and fail this test.
        GradingFixture f = seedSubmittedAttempt(2);

        List<Outcome<Reply>> outcomes = ConcurrentRunner.run(List.of(
                () -> grade(f.attempt(), f.owner(), f.essays().get(0), "3"),
                () -> grade(f.attempt(), f.assistant(), f.essays().get(0), "0")), TIMEOUT);

        outcomes.forEach(o -> assertThat(o.succeeded()).as("grade: %s", o.error()).isTrue());
        assertThat(outcomes.stream().map(o -> o.value().status()).toList())
                .allSatisfy(status -> assertThat(status).isIn(200, 409));
        assertThat(outcomes.stream().filter(o -> o.value().status() == 200).count()).isGreaterThanOrEqualTo(1);
        assertScoreMatchesAnswers(f.attempt());
        assertThat(jdbc.queryForObject("SELECT status FROM assessment_attempts WHERE id = ?", String.class,
                f.attempt())).isEqualTo("SUBMITTED");
    }

    @Test
    void anOfflinePracticeRecordCannotBeGradedAndKeepsItsNullScore() throws Exception {
        UUID owner = seedUser();
        UUID student = seedUser();
        UUID course = seedCourse(owner);
        enrol(student, course);
        UUID assessment = seedAssessment(course, owner, "PRACTICE", 1, null);
        UUID question = seedQuestion(assessment, 1, "ESSAY", null, "10.00");
        UUID attempt = UUID.randomUUID();
        // Same shape as AssessmentApiAdapter.recordOfflinePractice: GRADED, offline, no score and no answer rows.
        jdbc.update("INSERT INTO assessment_attempts (id, assessment_id, student_id, status, score, submitted_at, "
                + "is_offline_sync) VALUES (?, ?, ?, 'GRADED', NULL, now(), TRUE)", attempt, assessment, student);

        Reply reply = grade(attempt, owner, question, "5");

        assertThat(reply.status()).isEqualTo(409);
        assertThat(reply.code()).isEqualTo("ATTEMPT_NOT_GRADABLE");
        assertThat(jdbc.queryForObject("SELECT score FROM assessment_attempts WHERE id = ?", BigDecimal.class,
                attempt)).isNull();
    }

    // ------------------------------------------------------------------ (e) expiry

    @Test
    void submittingAfterTheDeadlineIsRefusedWithAttemptExpiredAndStoresNothing() throws Exception {
        UUID owner = seedUser();
        UUID student = seedUser();
        UUID course = seedCourse(owner);
        enrol(student, course);
        UUID assessment = seedAssessment(course, owner, "GRADED", 1, 30);
        UUID question = seedQuestion(assessment, 1, "MULTIPLE_CHOICE", "A", "2.00");
        UUID attempt = UUID.randomUUID();
        // Started an hour ago with a 30 minute limit: the deadline passed 30 minutes ago.
        Instant deadline = Instant.now().minus(30, ChronoUnit.MINUTES);
        jdbc.update("INSERT INTO assessment_attempts (id, assessment_id, student_id, status, started_at, deadline_at) "
                + "VALUES (?, ?, ?, 'IN_PROGRESS', ?, ?)", attempt, assessment, student,
                Timestamp.from(deadline.minus(30, ChronoUnit.MINUTES)), Timestamp.from(deadline));

        Reply late = submit(attempt, student, answer(question, "A"));

        assertThat(late.status()).isEqualTo(409);
        assertThat(late.code()).isEqualTo("ATTEMPT_EXPIRED");
        assertThat(count("SELECT count(*) FROM attempt_answers WHERE attempt_id = ?", attempt)).isZero();
        assertThat(jdbc.queryForObject("SELECT status FROM assessment_attempts WHERE id = ?", String.class, attempt))
                .isEqualTo("IN_PROGRESS");
    }

    // ------------------------------------------------------------------ (f) what the student sees of a result

    private Reply result(UUID attempt, UUID student) throws Exception {
        return call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/v1/attempts/{id}/result", attempt), student);
    }

    @Test
    void aGradedMultipleChoiceAttemptShowsItsScoreAtOnceWhenSubmittedButNeverTheKey() throws Exception {
        UUID owner = seedUser();
        UUID student = seedUser();
        UUID course = seedCourse(owner);
        enrol(student, course);
        UUID assessment = seedAssessment(course, owner, "GRADED", 1, null);
        UUID question = seedQuestion(assessment, 1, "MULTIPLE_CHOICE", "A", "2.00");
        jdbc.update("UPDATE assessment_questions SET explanation = 'because A' WHERE id = ?", question);
        UUID attempt = UUID.fromString(start(assessment, student).text("$.attemptId"));

        Reply submitted = submit(attempt, student, answer(question, "A"));
        Reply result = result(attempt, student);

        // No publication step: the score and the per-question points are in the submit response and in the result.
        for (Reply reply : List.of(submitted, result)) {
            assertThat(reply.status()).isEqualTo(200);
            assertThat(JsonPath.<String>read(reply.body(), "$.status")).isEqualTo("GRADED");
            assertThat(JsonPath.<Number>read(reply.body(), "$.totalScore").doubleValue()).isEqualTo(2.0);
            assertThat(JsonPath.<Number>read(reply.body(), "$.details[0].earnedPoints").doubleValue()).isEqualTo(2.0);
            assertThat(JsonPath.<Object>read(reply.body(), "$.details[0].correctAnswer")).isNull();
            assertThat(JsonPath.<Object>read(reply.body(), "$.details[0].explanation")).isNull();
            assertThat(reply.body()).doesNotContain("because A").doesNotContain("gradesPublished");
        }
    }

    @Test
    void anAttemptWithAnUngradedEssayStaysSubmittedWithItsPartialScoreUntilTheEssayIsGraded() throws Exception {
        GradingFixture f = seedSubmittedAttempt(1);
        UUID student = jdbc.queryForObject("SELECT student_id FROM assessment_attempts WHERE id = ?", UUID.class,
                f.attempt());

        Reply before = result(f.attempt(), student);

        // The auto-graded choice question (1 point) counts already; the essay has no points or feedback yet.
        assertThat(before.status()).isEqualTo(200);
        assertThat(JsonPath.<String>read(before.body(), "$.status")).isEqualTo("SUBMITTED");
        assertThat(JsonPath.<Number>read(before.body(), "$.totalScore").doubleValue()).isEqualTo(1.0);
        assertThat(JsonPath.<Object>read(before.body(), "$.details[1].earnedPoints")).isNull();
        assertThat(JsonPath.<Object>read(before.body(), "$.details[1].instructorFeedback")).isNull();

        assertThat(grade(f.attempt(), f.owner(), f.essays().get(0), "4").status()).isEqualTo(200);
        Reply after = result(f.attempt(), student);

        assertThat(JsonPath.<String>read(after.body(), "$.status")).isEqualTo("GRADED");
        assertThat(JsonPath.<Number>read(after.body(), "$.totalScore").doubleValue()).isEqualTo(5.0);
        assertThat(JsonPath.<Number>read(after.body(), "$.details[1].earnedPoints").doubleValue()).isEqualTo(4.0);
        assertThat(after.text("$.details[1].instructorFeedback")).isEqualTo("by 4");
        assertThat(JsonPath.<Object>read(after.body(), "$.details[0].correctAnswer")).isNull();
    }

    @Test
    void aGradedAttemptCanStillBeRegradedAndTheStudentSeesTheNewScore() throws Exception {
        GradingFixture f = seedSubmittedAttempt(1);
        UUID student = jdbc.queryForObject("SELECT student_id FROM assessment_attempts WHERE id = ?", UUID.class,
                f.attempt());
        assertThat(grade(f.attempt(), f.owner(), f.essays().get(0), "4").status()).isEqualTo(200);

        // The score was visible after the first grade; regrading is allowed (no publication lock any more).
        assertThat(grade(f.attempt(), f.owner(), f.essays().get(0), "9").status()).isEqualTo(200);

        assertThat(JsonPath.<Number>read(result(f.attempt(), student).body(), "$.totalScore").doubleValue())
                .isEqualTo(10.0);
        assertScoreMatchesAnswers(f.attempt());
    }

    @Test
    void aPracticeResultStillShowsTheKeyAndTheExplanation() throws Exception {
        UUID owner = seedUser();
        UUID student = seedUser();
        UUID course = seedCourse(owner);
        enrol(student, course);
        UUID assessment = seedAssessment(course, owner, "PRACTICE", 1, null);
        UUID question = seedQuestion(assessment, 1, "MULTIPLE_CHOICE", "A", "2.00");
        jdbc.update("UPDATE assessment_questions SET explanation = 'because A' WHERE id = ?", question);
        UUID attempt = UUID.fromString(start(assessment, student).text("$.attemptId"));
        assertThat(submit(attempt, student, answer(question, "A")).status()).isEqualTo(200);

        Reply result = result(attempt, student);

        assertThat(JsonPath.<Number>read(result.body(), "$.totalScore").doubleValue()).isEqualTo(2.0);
        assertThat(result.text("$.details[0].correctAnswer")).isEqualTo("A");
        assertThat(result.text("$.details[0].explanation")).isEqualTo("because A");
    }

    @Test
    void anAttemptInProgressExposesNeitherTheKeyNorAnyScoreThroughTheResultEndpoint() throws Exception {
        UUID owner = seedUser();
        UUID student = seedUser();
        UUID course = seedCourse(owner);
        enrol(student, course);
        UUID assessment = seedAssessment(course, owner, "GRADED", 1, null);
        UUID question = seedQuestion(assessment, 1, "MULTIPLE_CHOICE", "A", "2.00");
        jdbc.update("UPDATE assessment_questions SET explanation = 'because A' WHERE id = ?", question);
        UUID attempt = UUID.fromString(start(assessment, student).text("$.attemptId"));

        Reply result = result(attempt, student);

        // An unsubmitted attempt must not reveal the key: the student could copy it into a submission.
        assertThat(result.status()).isEqualTo(200);
        assertThat(JsonPath.<String>read(result.body(), "$.status")).isEqualTo("IN_PROGRESS");
        assertThat(JsonPath.<Object>read(result.body(), "$.totalScore")).isNull();
        assertThat(JsonPath.<Object>read(result.body(), "$.details[0].earnedPoints")).isNull();
        assertThat(JsonPath.<Object>read(result.body(), "$.details[0].correctAnswer")).isNull();
        assertThat(JsonPath.<Object>read(result.body(), "$.details[0].explanation")).isNull();
        assertThat(result.body()).doesNotContain("because A");
    }

    @Test
    void aStudentCannotReadTheResultOfAnotherStudentsAttempt() throws Exception {
        GradingFixture f = seedSubmittedAttempt(0);
        UUID course = jdbc.queryForObject("SELECT a.course_id FROM assessments a JOIN assessment_attempts t "
                + "ON t.assessment_id = a.id WHERE t.id = ?", UUID.class, f.attempt());
        UUID otherStudent = seedUser();
        enrol(otherStudent, course);

        Reply reply = result(f.attempt(), otherStudent);

        assertThat(reply.status()).isEqualTo(403);
        assertThat(reply.code()).isEqualTo("FORBIDDEN_ATTEMPT");
        assertThat(reply.body()).doesNotContain("totalScore");
    }
}
