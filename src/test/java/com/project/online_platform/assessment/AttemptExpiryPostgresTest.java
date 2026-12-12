package com.project.online_platform.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import com.project.online_platform.assessment.service.AttemptExpiryService;
import com.project.online_platform.support.ConcurrentRunner;
import com.project.online_platform.support.ConcurrentRunner.Outcome;

/**
 * The expiry job against real PostgreSQL. Bug it fixes: an attempt past its deadline stayed IN_PROGRESS forever, kept
 * counting against {@code maxAttempts} and could never be graded. The job is called directly ({@code scan()}), not
 * through its schedule, so the tests do not depend on timing.
 */
@AutoConfigureMockMvc
class AttemptExpiryPostgresTest extends AssessmentHttpTestBase {

    @Autowired
    private AttemptExpiryService expiry;

    private String statusOf(UUID attempt) {
        return jdbc.queryForObject("SELECT status FROM assessment_attempts WHERE id = ?", String.class, attempt);
    }

    @Test
    void anAttemptPastDeadlinePlusGraceIsSubmittedFromItsDraftAndMarkedAutoSubmitted() throws Exception {
        Quiz quiz = seedGradedQuiz();
        UUID right = seedQuestion(quiz.assessment(), 1, "MULTIPLE_CHOICE", "A", "2.00");
        UUID wrong = seedQuestion(quiz.assessment(), 2, "MULTIPLE_CHOICE", "A", "3.00");
        UUID unanswered = seedQuestion(quiz.assessment(), 3, "MULTIPLE_CHOICE", "A", "4.00");
        UUID attempt = seedOpenAttempt(quiz.assessment(), quiz.student(), 600);
        // The draft is written while the attempt is still open; the deadline is moved back afterwards.
        jdbc.update("UPDATE assessment_attempts SET deadline_at = now() + interval '5 minutes' WHERE id = ?", attempt);
        assertThat(autosave(attempt, quiz.student(), 0, answers(right, "A", wrong, "B")).status()).isEqualTo(200);
        jdbc.update("UPDATE assessment_attempts SET deadline_at = now() - interval '10 minutes' WHERE id = ?", attempt);

        int closed = expiry.scan();

        assertThat(closed).isEqualTo(1);
        assertThat(jdbc.queryForMap("SELECT status, score, auto_submitted FROM assessment_attempts WHERE id = ?",
                attempt)).containsEntry("status", "GRADED").containsEntry("score", new BigDecimal("2.00"))
                .containsEntry("auto_submitted", true);
        assertThat(count("SELECT count(*) FROM attempt_answers WHERE attempt_id = ?", attempt)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT earned_points FROM attempt_answers WHERE attempt_id = ? AND "
                + "question_id = ?", BigDecimal.class, attempt, unanswered)).isEqualByComparingTo("0");
    }

    @Test
    void anExpiredAttemptWithAnEssayWaitsForManualGrading() {
        Quiz quiz = seedGradedQuiz();
        seedQuestion(quiz.assessment(), 1, "MULTIPLE_CHOICE", "A", "2.00");
        UUID essay = seedQuestion(quiz.assessment(), 2, "ESSAY", null, "5.00");
        UUID attempt = seedOpenAttempt(quiz.assessment(), quiz.student(), 600);

        expiry.scan();

        assertThat(statusOf(attempt)).isEqualTo("SUBMITTED");
        assertThat(jdbc.queryForObject("SELECT earned_points FROM attempt_answers WHERE attempt_id = ? AND "
                + "question_id = ?", BigDecimal.class, attempt, essay)).isNull();
    }

    @Test
    void attemptsWithinGraceWithoutDeadlineOrOfPublishedGradesAreLeftAlone() throws Exception {
        Quiz quiz = seedGradedQuiz();
        seedQuestion(quiz.assessment(), 1, "MULTIPLE_CHOICE", "A", "2.00");
        UUID withinGrace = seedOpenAttempt(quiz.assessment(), quiz.student(), 5);
        UUID noDeadline = seedOpenAttempt(quiz.assessment(), seedEnrolled(quiz), -1);
        Quiz published = seedGradedQuiz();
        seedQuestion(published.assessment(), 1, "MULTIPLE_CHOICE", "A", "2.00");
        UUID afterPublish = seedOpenAttempt(published.assessment(), published.student(), 600);
        assertThat(call(post("/api/v1/assessments/{id}/publish-grades", published.assessment()), published.owner())
                .status()).isEqualTo(200);

        int closed = expiry.scan();

        assertThat(closed).isZero();
        assertThat(List.of(statusOf(withinGrace), statusOf(noDeadline), statusOf(afterPublish)))
                .containsOnly("IN_PROGRESS");
    }

    private UUID seedEnrolled(Quiz quiz) {
        UUID other = seedUser();
        enrol(other, quiz.course());
        return other;
    }

    @Test
    void scanningAgainOrFromTwoThreadsClosesEachAttemptExactlyOnce() {
        Quiz quiz = seedGradedQuiz();
        UUID choice = seedQuestion(quiz.assessment(), 1, "MULTIPLE_CHOICE", "A", "2.00");
        UUID attempt = seedOpenAttempt(quiz.assessment(), quiz.student(), 600);

        List<Outcome<Integer>> outcomes = ConcurrentRunner.repeat(2, expiry::scan, TIMEOUT);

        outcomes.forEach(o -> assertThat(o.succeeded()).as("scan: %s", o.error()).isTrue());
        assertThat(outcomes.stream().mapToInt(Outcome::value).sum()).isEqualTo(1);
        assertThat(expiry.scan()).isZero();
        assertThat(count("SELECT count(*) FROM attempt_answers WHERE attempt_id = ? AND question_id = ?", attempt,
                choice)).isEqualTo(1);
        assertThat(statusOf(attempt)).isEqualTo("GRADED");
    }

    @Test
    void aScanRacingWithPublishGradesNeverScoresAnAttemptAfterThePublication() {
        Quiz quiz = seedGradedQuiz();
        seedQuestion(quiz.assessment(), 1, "MULTIPLE_CHOICE", "A", "2.00");
        UUID attempt = seedOpenAttempt(quiz.assessment(), quiz.student(), 600);

        List<Outcome<Object>> outcomes = ConcurrentRunner.run(List.of(
                () -> expiry.scan(),
                () -> publish(quiz)), TIMEOUT);

        outcomes.forEach(o -> assertThat(o.succeeded()).as("call: %s", o.error()).isTrue());
        // Both orders are legal: the scan closed the attempt first (then publication saw it GRADED), or publication
        // won and the scan left the attempt open. Never a deadlock and never a score added after publication.
        assertThat(outcomes.get(1).value()).isEqualTo(200);
        assertThat(statusOf(attempt)).isIn("GRADED", "IN_PROGRESS");
    }

    private Object publish(Quiz quiz) throws Exception {
        return call(post("/api/v1/assessments/{id}/publish-grades", quiz.assessment()), quiz.owner()).status();
    }
}
