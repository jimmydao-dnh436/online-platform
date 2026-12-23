package com.project.online_platform.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.math.BigDecimal;
import java.sql.Connection;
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

import com.project.online_platform.assessment.service.AttemptExpiryService;
import com.project.online_platform.support.ConcurrentRunner;
import com.project.online_platform.support.ConcurrentRunner.Outcome;

/**
 * Operations on one attempt that really overlap: grading against submit and against the expiry job, and submit against
 * the expiry job and an autosave. Whatever the order, no request may fail with a server error, the stored score must be
 * the sum of the stored points and the autosaved draft must not be lost.
 */
@AutoConfigureMockMvc
class AssessmentRacePostgresTest extends AssessmentHttpTestBase {

    private static final int ROUNDS = 8;

    @Autowired
    private AttemptExpiryService expiry;

    @Autowired
    private DataSource dataSource;

    /** A quiz with one choice question (key A, 2 points) and one essay (5 points). */
    private record Mixed(Quiz quiz, UUID choice, UUID essay) {
    }

    private Mixed seedMixedQuiz() {
        Quiz quiz = seedGradedQuiz();
        return new Mixed(quiz, seedQuestion(quiz.assessment(), 1, "MULTIPLE_CHOICE", "A", "2.00"),
                seedQuestion(quiz.assessment(), 2, "ESSAY", null, "5.00"));
    }

    /** Grades the essay as if the grader had seen the attempt right after its submission (version 1). */
    private Reply grade(UUID attempt, Mixed m) throws Exception {
        return call(put("/api/v1/attempts/{id}/grade", attempt).contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedVersion\":1,\"grades\":[{\"questionId\":\"" + m.essay()
                        + "\",\"earnedPoints\":4}]}"), m.quiz().owner());
    }

    private void assertScoreIsTheSumOfThePoints(UUID attempt) {
        BigDecimal sum = jdbc.queryForObject("SELECT coalesce(sum(earned_points), 0) FROM attempt_answers "
                + "WHERE attempt_id = ?", BigDecimal.class, attempt);
        assertThat(jdbc.queryForObject("SELECT score FROM assessment_attempts WHERE id = ?", BigDecimal.class,
                attempt)).isEqualByComparingTo(sum);
        assertThat(count("SELECT count(*) FROM attempt_answers WHERE attempt_id = ?", attempt)).isEqualTo(2);
    }

    private String storedAnswer(UUID attempt, UUID question) {
        return jdbc.queryForObject("SELECT answer_text FROM attempt_answers WHERE attempt_id = ? AND question_id = ?",
                String.class, attempt, question);
    }

    @Test
    void gradingWhileTheAttemptIsBeingSubmittedNeverFailsAndKeepsTheScoreConsistent() {
        for (int round = 0; round < ROUNDS; round++) {
            Mixed m = seedMixedQuiz();
            UUID attempt = seedOpenAttempt(m.quiz().assessment(), m.quiz().student(), -1);

            List<Outcome<Reply>> outcomes = ConcurrentRunner.run(List.of(
                    () -> submit(attempt, m.quiz().student(), answers(m.choice(), "A", m.essay(), "text")),
                    () -> grade(attempt, m)), TIMEOUT);

            outcomes.forEach(o -> assertThat(o.succeeded()).as("call: %s", o.error()).isTrue());
            assertThat(outcomes.get(0).value().status()).isEqualTo(200);
            assertThat(outcomes.get(1).value().status()).isIn(200, 400, 409);
            assertScoreIsTheSumOfThePoints(attempt);
        }
    }

    @Test
    void gradingWhileTheExpiryJobClosesTheAttemptNeverFailsAndKeepsTheScoreConsistent() {
        for (int round = 0; round < ROUNDS; round++) {
            Mixed m = seedMixedQuiz();
            UUID attempt = seedOpenAttempt(m.quiz().assessment(), m.quiz().student(), 600);

            List<Outcome<Object>> outcomes = ConcurrentRunner.run(List.of(
                    () -> (Object) expiry.scan(),
                    () -> (Object) grade(attempt, m)), TIMEOUT);

            outcomes.forEach(o -> assertThat(o.succeeded()).as("call: %s", o.error()).isTrue());
            assertThat(((Reply) outcomes.get(1).value()).status()).isIn(200, 400, 409);
            assertScoreIsTheSumOfThePoints(attempt);
        }
    }

    @Test
    void anExpiredAttemptKeepsItsDraftWhenSubmitAutosaveAndTheExpiryJobArriveTogether() throws Exception {
        Mixed m = seedMixedQuiz();
        UUID student = m.quiz().student();
        UUID attempt = seedOpenAttempt(m.quiz().assessment(), student, -1);
        assertThat(autosave(attempt, student, 0, answers(m.choice(), "A", m.essay(), "kept")).status()).isEqualTo(200);
        jdbc.update("UPDATE assessment_attempts SET deadline_at = now() - interval '10 minutes' WHERE id = ?", attempt);

        ExecutorService pool = Executors.newFixedThreadPool(3);
        try (Connection holder = dataSource.getConnection()) {
            holder.setAutoCommit(false);
            lock(holder, "SELECT id FROM assessments WHERE id = ? FOR UPDATE", m.quiz().assessment());
            Future<Reply> submitted = pool.submit(() -> submit(attempt, student, "[]"));
            Future<Integer> scanned = pool.submit(expiry::scan);
            awaitLockWaiters(2);
            // Refused without waiting: the draft columns are only written while the attempt is in time.
            Reply late = pool.submit(() -> autosave(attempt, student, 1, answers(m.essay(), "too late")))
                    .get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
            holder.rollback();

            assertThat(late.status()).isEqualTo(409);
            assertThat(late.code()).isEqualTo("ATTEMPT_EXPIRED");
            assertThat(submitted.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).status()).isIn(200, 409);
            scanned.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        assertThat(storedAnswer(attempt, m.essay())).isEqualTo("kept");
        assertThat(storedAnswer(attempt, m.choice())).isEqualTo("A");
        assertThat(jdbc.queryForObject("SELECT auto_submitted FROM assessment_attempts WHERE id = ?", Boolean.class,
                attempt)).isTrue();
        assertScoreIsTheSumOfThePoints(attempt);
    }

    @Test
    void anAutosaveThatIsAcceptedWhileTheAttemptIsBeingSubmittedEndsUpInTheAnswers() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Mixed m = seedMixedQuiz();
            UUID student = m.quiz().student();
            UUID attempt = seedOpenAttempt(m.quiz().assessment(), student, -1);
            assertThat(autosave(attempt, student, 0, answers(m.essay(), "first")).status()).isEqualTo(200);

            List<Outcome<Object>> outcomes = ConcurrentRunner.run(List.of(
                    () -> (Object) submit(attempt, student, "[]"),
                    () -> (Object) autosave(attempt, student, 1, answers(m.essay(), "second")),
                    () -> (Object) expiry.scan()), TIMEOUT);

            outcomes.forEach(o -> assertThat(o.succeeded()).as("call: %s", o.error()).isTrue());
            assertThat(((Reply) outcomes.get(0).value()).status()).isEqualTo(200);
            Reply saved = (Reply) outcomes.get(1).value();
            assertThat(saved.status()).isIn(200, 409);
            assertThat(storedAnswer(attempt, m.essay())).isEqualTo(saved.status() == 200 ? "second" : "first");
            assertScoreIsTheSumOfThePoints(attempt);
        }
    }
}
