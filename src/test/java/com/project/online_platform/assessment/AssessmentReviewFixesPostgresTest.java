package com.project.online_platform.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;

import com.jayway.jsonpath.JsonPath;

/**
 * Review findings of the Assessment and Offline modules, against real PostgreSQL behind the real HTTP layer: who may
 * grade, lost updates between graders, request validation, the grace period, unavailable courses, the client timestamps
 * of offline records and the learner's own attempt history.
 */
@AutoConfigureMockMvc
class AssessmentReviewFixesPostgresTest extends AssessmentHttpTestBase {

    @Autowired
    private DataSource dataSource;

    // ------------------------------------------------------------------ helpers

    private Reply gradingView(UUID attempt, UUID grader) throws Exception {
        return call(get("/api/v1/attempts/{id}/grading", attempt), grader);
    }

    private static String gradeBody(Long expectedVersion, Object... questionAndPoints) {
        StringBuilder grades = new StringBuilder("[");
        for (int i = 0; i < questionAndPoints.length; i += 2) {
            grades.append(i == 0 ? "" : ",").append("{\"questionId\":\"").append(questionAndPoints[i])
                    .append("\",\"earnedPoints\":").append(questionAndPoints[i + 1]).append('}');
        }
        grades.append(']');
        return "{" + (expectedVersion == null ? "" : "\"expectedVersion\":" + expectedVersion + ",")
                + "\"grades\":" + grades + "}";
    }

    private Reply grade(UUID attempt, UUID grader, String body) throws Exception {
        return call(put("/api/v1/attempts/{id}/grade", attempt).contentType(MediaType.APPLICATION_JSON)
                .content(body), grader);
    }

    private long versionOf(UUID attempt) {
        return jdbc.queryForObject("SELECT version FROM assessment_attempts WHERE id = ?", Long.class, attempt);
    }

    /** A submitted attempt of the quiz's student with two essays (10 points each), both still ungraded. */
    private record Essays(Quiz quiz, UUID attempt, UUID first, UUID second) {
    }

    private Essays seedSubmittedEssays() throws Exception {
        Quiz quiz = seedGradedQuiz();
        UUID first = seedQuestion(quiz.assessment(), 1, "ESSAY", null, "10.00");
        UUID second = seedQuestion(quiz.assessment(), 2, "ESSAY", null, "10.00");
        UUID attempt = UUID.fromString(start(quiz.assessment(), quiz.student()).at("$.attemptId"));
        assertThat(submit(attempt, quiz.student(), answers(first, "one", second, "two")).status()).isEqualTo(200);
        return new Essays(quiz, attempt, first, second);
    }

    private void hideCourse(UUID course) {
        jdbc.update("UPDATE courses SET status = 'HIDDEN' WHERE id = ?", course);
    }

    private Reply download(UUID assessment, UUID student) throws Exception {
        return call(get("/api/v1/offline/practice-packages/{id}", assessment), student);
    }

    private Reply sync(UUID student, String... items) throws Exception {
        return call(post("/api/v1/offline/sync").contentType(MediaType.APPLICATION_JSON)
                .content("{\"items\":[" + String.join(",", items) + "]}"), student);
    }

    private static String item(UUID local, UUID assessment) {
        return "{\"localAttemptId\":\"" + local + "\",\"assessmentId\":\"" + assessment
                + "\",\"score\":1,\"startedAt\":\"2026-01-01T10:00:00Z\",\"completedAt\":\"2026-01-01T10:20:00Z\"}";
    }

    /** A published PRACTICE quiz of the same course, worth 2 points (the offline items report a score of 1). */
    private UUID seedPractice(Quiz quiz) {
        UUID practice = seedAssessment(quiz.course(), quiz.owner(), "PRACTICE", null, null);
        seedQuestion(practice, 1, "MULTIPLE_CHOICE", "A", "2.00");
        return practice;
    }

    // ------------------------------------------------------------------ M1 own attempt

    @Test
    void aCourseTeamGraderCannotOpenOrGradeTheirOwnAttempt() throws Exception {
        Essays e = seedSubmittedEssays();
        // Historic data: the enrolled student was later made a grading assistant of the same course.
        addAssistant(e.quiz().course(), e.quiz().student(), e.quiz().owner(), true);
        long version = versionOf(e.attempt());

        Reply view = gradingView(e.attempt(), e.quiz().student());
        Reply graded = grade(e.attempt(), e.quiz().student(), gradeBody(version, e.first(), "10"));

        assertThat(view.status()).isEqualTo(403);
        assertThat(view.code()).isEqualTo("CANNOT_GRADE_OWN_ATTEMPT");
        assertThat(graded.status()).isEqualTo(403);
        assertThat(graded.code()).isEqualTo("CANNOT_GRADE_OWN_ATTEMPT");
        assertThat(count("SELECT count(*) FROM attempt_answers WHERE attempt_id = ? AND earned_points IS NOT NULL",
                e.attempt())).isZero();
        // Another grader is not affected.
        assertThat(gradingView(e.attempt(), e.quiz().owner()).status()).isEqualTo(200);
    }

    // ------------------------------------------------------------------ grader version

    @Test
    void theSecondOfTwoGradersWorkingFromTheSameDataGetsAVersionConflict() throws Exception {
        Essays e = seedSubmittedEssays();
        Number seen = gradingView(e.attempt(), e.quiz().owner()).at("$.version");

        Reply first = grade(e.attempt(), e.quiz().owner(), gradeBody(seen.longValue(), e.first(), "7"));
        Reply second = grade(e.attempt(), e.quiz().owner(), gradeBody(seen.longValue(), e.first(), "2"));

        assertThat(first.status()).isEqualTo(200);
        assertThat(second.status()).isEqualTo(409);
        assertThat(second.code()).isEqualTo("GRADE_VERSION_CONFLICT");
        assertThat(jdbc.queryForObject("SELECT score FROM assessment_attempts WHERE id = ?", BigDecimal.class,
                e.attempt())).isEqualByComparingTo("7");
        // The response of a successful grading carries the version to send next.
        Number next = first.at("$.version");
        assertThat(next.longValue()).isEqualTo(versionOf(e.attempt()));
        assertThat(grade(e.attempt(), e.quiz().owner(), gradeBody(next.longValue(), e.first(), "2")).status())
                .isEqualTo(200);
    }

    @Test
    void aGradingThatLeavesTheTotalAndTheStatusUnchangedStillChangesTheVersion() throws Exception {
        Essays e = seedSubmittedEssays();
        Reply graded = grade(e.attempt(), e.quiz().owner(),
                gradeBody(versionOf(e.attempt()), e.first(), "4", e.second(), "4"));
        assertThat(graded.status()).isEqualTo(200);
        long before = versionOf(e.attempt());

        // Same total (8) and same status (GRADED), only the points of the two answers move.
        Reply moved = grade(e.attempt(), e.quiz().owner(), gradeBody(before, e.first(), "5", e.second(), "3"));
        Reply stale = grade(e.attempt(), e.quiz().owner(), gradeBody(before, e.first(), "4", e.second(), "4"));

        assertThat(moved.status()).isEqualTo(200);
        assertThat(versionOf(e.attempt())).isGreaterThan(before);
        assertThat(((Number) moved.at("$.version")).longValue()).isEqualTo(versionOf(e.attempt()));
        assertThat(stale.status()).isEqualTo(409);
        assertThat(stale.code()).isEqualTo("GRADE_VERSION_CONFLICT");
    }

    @Test
    void gradingWithoutAnExpectedVersionIsRejected() throws Exception {
        Essays e = seedSubmittedEssays();

        Reply reply = grade(e.attempt(), e.quiz().owner(), gradeBody(null, e.first(), "4"));

        assertThat(reply.status()).isEqualTo(400);
        assertThat(reply.code()).isEqualTo("VALIDATION_ERROR");
    }

    // ------------------------------------------------------------------ M2 multi-line question content

    @Test
    void aQuestionCanBeEditedWithMultiLineContent() throws Exception {
        Quiz quiz = seedGradedQuiz();
        UUID question = seedQuestion(quiz.assessment(), 1, "ESSAY", null, "10.00");
        jdbc.update("UPDATE assessments SET status = 'DRAFT' WHERE id = ?", quiz.assessment());

        Reply reply = call(patch("/api/v1/assessments/{a}/questions/{q}", quiz.assessment(), question)
                .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"Line one\\nLine two\"}"),
                quiz.owner());
        Reply blank = call(patch("/api/v1/assessments/{a}/questions/{q}", quiz.assessment(), question)
                .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\" \\n \"}"), quiz.owner());

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.<String>at("$.questions[0].content")).isEqualTo("Line one\nLine two");
        assertThat(blank.status()).isEqualTo(400);
    }

    // ------------------------------------------------------------------ M3 start within the grace period

    @Test
    void startingWithinTheGracePeriodResumesTheOpenAttemptEvenWhenNoAttemptIsLeft() throws Exception {
        Quiz quiz = seedGradedQuiz();
        seedQuestion(quiz.assessment(), 1, "MULTIPLE_CHOICE", "A", "2.00");
        jdbc.update("UPDATE assessments SET max_attempts = 1 WHERE id = ?", quiz.assessment());
        UUID open = seedOpenAttempt(quiz.assessment(), quiz.student(), 5);

        Reply reply = start(quiz.assessment(), quiz.student());

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.<String>at("$.attemptId")).isEqualTo(open.toString());
    }

    // ------------------------------------------------------------------ M5 null list elements

    @Test
    void aNullElementInARequestListIsAValidationError() throws Exception {
        Quiz quiz = seedGradedQuiz();
        seedQuestion(quiz.assessment(), 1, "MULTIPLE_CHOICE", "A", "2.00");
        UUID attempt = UUID.fromString(start(quiz.assessment(), quiz.student()).at("$.attemptId"));

        List<Reply> replies = List.of(
                submit(attempt, quiz.student(), "[null]"),
                autosave(attempt, quiz.student(), 0, "[null]"),
                grade(attempt, quiz.owner(), "{\"expectedVersion\":0,\"grades\":[null]}"),
                sync(quiz.student(), "null"));

        assertThat(replies).allSatisfy(reply -> {
            assertThat(reply.status()).isEqualTo(400);
            assertThat(reply.code()).isEqualTo("VALIDATION_ERROR");
        });
    }

    // ------------------------------------------------------------------ T1 permission before the locks

    @Test
    void aCallerWithoutPermissionIsRefusedWithoutWaitingForTheRowLocks() throws Exception {
        Quiz quiz = seedGradedQuiz();
        UUID question = seedQuestion(quiz.assessment(), 1, "ESSAY", null, "10.00");
        UUID attempt = seedOpenAttempt(quiz.assessment(), quiz.student(), -1);
        UUID stranger = seedUser();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try (Connection holder = dataSource.getConnection()) {
            holder.setAutoCommit(false);
            lock(holder, "SELECT id FROM assessments WHERE id = ? FOR UPDATE", quiz.assessment());
            lock(holder, "SELECT id FROM assessment_attempts WHERE id = ? FOR UPDATE", attempt);
            try {
                List<Future<Reply>> calls = List.of(
                        pool.submit(() -> start(quiz.assessment(), stranger)),
                        pool.submit(() -> submit(attempt, stranger, "[]")),
                        pool.submit(() -> call(patch("/api/v1/assessments/{id}", quiz.assessment())
                                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"x\"}"), stranger)),
                        pool.submit(() -> call(patch("/api/v1/assessments/{a}/questions/{q}", quiz.assessment(),
                                question).contentType(MediaType.APPLICATION_JSON).content("{\"points\":1}"),
                                stranger)),
                        pool.submit(() -> call(post("/api/v1/assessments/{id}/publish", quiz.assessment()),
                                stranger)));
                for (Future<Reply> future : calls) {
                    assertThat(future.get(5, TimeUnit.SECONDS).status()).isEqualTo(403);
                }
            } finally {
                holder.rollback();
            }
        } finally {
            pool.shutdownNow();
        }
    }

    // ------------------------------------------------------------------ T2 offline practice records

    @Test
    void anOfflinePracticeRecordKeepsTheClientStartTime() throws Exception {
        Quiz quiz = seedGradedQuiz();
        UUID practice = seedPractice(quiz);

        assertThat(sync(quiz.student(), item(UUID.randomUUID(), practice)).<String>at("$.results[0].status"))
                .isEqualTo("APPLIED");

        assertThat(count("SELECT count(*) FROM assessment_attempts WHERE student_id = ? "
                + "AND started_at = '2026-01-01T10:00:00Z' AND submitted_at = '2026-01-01T10:20:00Z'",
                quiz.student())).isEqualTo(1);
    }

    @Test
    void anItemStoredByAConcurrentRequestIsReportedDuplicateAndTheOtherItemsAreApplied() throws Exception {
        Quiz quiz = seedGradedQuiz();
        UUID practice = seedPractice(quiz);
        UUID local = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        UUID winner = UUID.randomUUID();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try (Connection holder = dataSource.getConnection()) {
            holder.setAutoCommit(false);
            // The competing request has inserted the record and not yet committed.
            try (PreparedStatement insert = holder.prepareStatement("INSERT INTO assessment_attempts "
                    + "(id, assessment_id, student_id, status, is_offline_sync, local_attempt_id, submitted_at) "
                    + "VALUES (?, ?, ?, 'GRADED', TRUE, ?, now())")) {
                insert.setObject(1, winner);
                insert.setObject(2, practice);
                insert.setObject(3, quiz.student());
                insert.setObject(4, local);
                insert.executeUpdate();
            }
            Future<Reply> future = pool.submit(() -> sync(quiz.student(), item(local, practice), item(other, practice)));
            // Release only once the request is stopped by the unique index behind the uncommitted row.
            awaitLockWaiters(1);
            holder.commit();

            Reply reply = future.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
            assertThat(reply.status()).isEqualTo(200);
            assertThat(reply.<String>at("$.results[0].status")).isEqualTo("DUPLICATE");
            assertThat(reply.<String>at("$.results[0].attemptId")).isEqualTo(winner.toString());
            assertThat(reply.<String>at("$.results[1].status")).isEqualTo("APPLIED");
        } finally {
            pool.shutdownNow();
        }
    }

    // ------------------------------------------------------------------ T3 question bounds

    @Test
    void aNullOrBlankOptionIsRejected() throws Exception {
        Quiz quiz = seedGradedQuiz();
        jdbc.update("UPDATE assessments SET status = 'DRAFT' WHERE id = ?", quiz.assessment());

        for (String options : List.of("[\\\"A\\\",null]", "[\\\"A\\\",\\\"  \\\"]")) {
            Reply reply = addQuestion(quiz, 1, options);

            assertThat(reply.status()).as(options).isEqualTo(400);
            assertThat(reply.code()).isEqualTo("INVALID_QUESTION_OPTIONS");
        }
    }

    @Test
    void anAssessmentTakesAtMostAsManyQuestionsAsASubmissionCanAnswer() throws Exception {
        Quiz quiz = seedGradedQuiz();
        jdbc.update("UPDATE assessments SET status = 'DRAFT' WHERE id = ?", quiz.assessment());
        jdbc.update("INSERT INTO assessment_questions (id, assessment_id, question_order, question_type, content, "
                + "points) SELECT gen_random_uuid(), ?, n, 'ESSAY', 'Question', 1 FROM generate_series(1, 499) n",
                quiz.assessment());

        assertThat(addQuestion(quiz, 500, "[\\\"A\\\",\\\"B\\\"]").status()).isEqualTo(201);
        Reply tooMany = addQuestion(quiz, 501, "[\\\"A\\\",\\\"B\\\"]");

        assertThat(tooMany.status()).isEqualTo(400);
        assertThat(tooMany.code()).isEqualTo("TOO_MANY_QUESTIONS");
    }

    private Reply addQuestion(Quiz quiz, int order, String escapedOptions) throws Exception {
        return call(post("/api/v1/assessments/{id}/questions", quiz.assessment())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"questionOrder\":" + order + ",\"questionType\":\"MULTIPLE_CHOICE\",\"content\":\"q\","
                        + "\"optionsJson\":\"" + escapedOptions + "\",\"correctAnswer\":\"A\",\"points\":1}"),
                quiz.owner());
    }

    // ------------------------------------------------------------------ unavailable course

    @Test
    void anUnavailableCourseRefusesANewAttemptADownloadAndAnOfflineRecord() throws Exception {
        Quiz quiz = seedGradedQuiz();
        seedQuestion(quiz.assessment(), 1, "MULTIPLE_CHOICE", "A", "2.00");
        UUID practice = seedPractice(quiz);
        hideCourse(quiz.course());

        Reply started = start(quiz.assessment(), quiz.student());
        Reply downloaded = download(practice, quiz.student());
        Reply synced = sync(quiz.student(), item(UUID.randomUUID(), practice));

        assertThat(started.status()).isEqualTo(403);
        assertThat(started.code()).isEqualTo("COURSE_NOT_AVAILABLE");
        assertThat(downloaded.status()).isEqualTo(403);
        assertThat(downloaded.code()).isEqualTo("COURSE_NOT_AVAILABLE");
        assertThat(synced.status()).isEqualTo(200);
        assertThat(synced.<String>at("$.results[0].status")).isEqualTo("REJECTED");
        assertThat(synced.<String>at("$.results[0].code")).isEqualTo("COURSE_NOT_AVAILABLE");
        assertThat(count("SELECT count(*) FROM assessment_attempts WHERE student_id = ?", quiz.student())).isZero();
    }

    @Test
    void anAttemptOpenedBeforeTheCourseWasHiddenCanStillBeFinishedAndRead() throws Exception {
        Quiz quiz = seedGradedQuiz();
        UUID question = seedQuestion(quiz.assessment(), 1, "MULTIPLE_CHOICE", "A", "2.00");
        UUID attempt = UUID.fromString(start(quiz.assessment(), quiz.student()).at("$.attemptId"));
        hideCourse(quiz.course());

        assertThat(start(quiz.assessment(), quiz.student()).status()).isEqualTo(200);
        assertThat(resume(attempt, quiz.student()).status()).isEqualTo(200);
        assertThat(autosave(attempt, quiz.student(), 0, answers(question, "A")).status()).isEqualTo(200);
        assertThat(submit(attempt, quiz.student(), "[]").status()).isEqualTo(200);
        assertThat(call(get("/api/v1/attempts/{id}/result", attempt), quiz.student()).status()).isEqualTo(200);
    }

    // ------------------------------------------------------------------ names and titles for the screens

    @Test
    void attemptViewsNameTheAssessmentAndTheGradingViewsNameTheStudent() throws Exception {
        Essays e = seedSubmittedEssays();
        Quiz quiz = e.quiz();
        String name = jdbc.queryForObject("SELECT display_name FROM users WHERE id = ?", String.class, quiz.student());
        String username = jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class,
                quiz.student());

        Reply detail = resume(e.attempt(), quiz.student());
        Reply result = call(get("/api/v1/attempts/{id}/result", e.attempt()), quiz.student());
        Reply view = gradingView(e.attempt(), quiz.owner());
        Reply list = call(get("/api/v1/assessments/{id}/attempts", quiz.assessment()), quiz.owner());

        for (Reply reply : List.of(detail, result, view)) {
            assertThat(reply.<String>at("$.assessmentTitle")).isEqualTo("Quiz");
            assertThat(reply.<String>at("$.courseId")).isEqualTo(quiz.course().toString());
        }
        assertThat(view.<String>at("$.studentId")).isEqualTo(quiz.student().toString());
        assertThat(view.<String>at("$.studentName")).isEqualTo(name);
        assertThat(view.<String>at("$.studentUsername")).isEqualTo(username);
        assertThat(list.<String>at("$.content[0].studentName")).isEqualTo(name);
        assertThat(list.<String>at("$.content[0].studentUsername")).isEqualTo(username);
        assertThat(list.body() + view.body()).doesNotContain("@example.test");
        // The learner's own views carry no grading data.
        assertThat(result.<Object>at("$.version")).isNull();
        assertThat(result.<Object>at("$.studentName")).isNull();
    }

    // ------------------------------------------------------------------ the learner's own attempts

    @Test
    void aLearnerListsOnlyTheirOwnAttemptsNewestFirstAndCanFilterByCourse() throws Exception {
        Quiz quiz = seedGradedQuiz();
        seedQuestion(quiz.assessment(), 1, "MULTIPLE_CHOICE", "A", "2.00");
        UUID secondCourse = seedCourse(quiz.owner());
        enrol(quiz.student(), secondCourse);
        UUID practice = seedAssessment(secondCourse, quiz.owner(), "PRACTICE", null, null);
        UUID classmate = seedUser();
        enrol(classmate, quiz.course());
        seedOpenAttempt(quiz.assessment(), classmate, -1);

        UUID open = seedOpenAttempt(quiz.assessment(), quiz.student(), -1);
        jdbc.update("UPDATE assessment_attempts SET score = 1 WHERE id = ?", open);
        UUID done = UUID.randomUUID();
        jdbc.update("INSERT INTO assessment_attempts (id, assessment_id, student_id, status, score, started_at, "
                + "submitted_at) VALUES (?, ?, ?, 'GRADED', 1.50, now(), now())", done, practice, quiz.student());

        Reply all = call(get("/api/v1/me/attempts"), quiz.student());
        Reply filtered = call(get("/api/v1/me/attempts").param("courseId", quiz.course().toString()), quiz.student());
        Reply paged = call(get("/api/v1/me/attempts").param("page", "1").param("size", "1"), quiz.student());

        assertThat(all.status()).isEqualTo(200);
        assertThat(all.<List<String>>at("$.content[*].attemptId")).containsExactly(done.toString(), open.toString());
        assertThat(all.<Integer>at("$.page.totalElements")).isEqualTo(2);
        assertThat(all.<String>at("$.content[0].assessmentId")).isEqualTo(practice.toString());
        assertThat(all.<String>at("$.content[0].assessmentTitle")).isEqualTo("Quiz");
        assertThat(all.<String>at("$.content[0].courseId")).isEqualTo(secondCourse.toString());
        assertThat(all.<String>at("$.content[0].courseTitle")).isEqualTo("Course " + secondCourse);
        assertThat(all.<String>at("$.content[0].type")).isEqualTo("PRACTICE");
        assertThat(all.<String>at("$.content[0].status")).isEqualTo("GRADED");
        assertThat(JsonPath.<Number>read(all.body(), "$.content[0].score").doubleValue()).isEqualTo(1.5);
        assertThat(all.<Object>at("$.content[0].submittedAt")).isNotNull();
        assertThat(all.<Object>at("$.content[0].maxAttempts")).isNull();
        // An open attempt shows no score.
        assertThat(all.<Object>at("$.content[1].score")).isNull();
        assertThat(all.<Integer>at("$.content[1].maxAttempts")).isEqualTo(3);
        assertThat(JsonPath.<Number>read(all.body(), "$.content[1].maxPoints").doubleValue()).isEqualTo(2.0);
        assertThat(all.<Object>at("$.content[1].startedAt")).isNotNull();
        assertThat(filtered.<List<String>>at("$.content[*].attemptId")).containsExactly(open.toString());
        assertThat(paged.<List<String>>at("$.content[*].attemptId")).containsExactly(open.toString());
    }
}
