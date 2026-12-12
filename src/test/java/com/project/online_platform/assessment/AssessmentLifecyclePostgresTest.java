package com.project.online_platform.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

/**
 * Lifecycle details of an attempt on real PostgreSQL: the status code of start versus resume, the submit grace
 * period, and the order of the grading list.
 */
@AutoConfigureMockMvc
class AssessmentLifecyclePostgresTest extends AssessmentHttpTestBase {

    @Test
    void startingCreatesWith201AndStartingAgainResumesTheOpenAttemptWith200() throws Exception {
        Quiz quiz = seedGradedQuiz();
        seedQuestion(quiz.assessment(), 1, "MULTIPLE_CHOICE", "A", "2.00");

        Reply created = start(quiz.assessment(), quiz.student());
        Reply resumed = start(quiz.assessment(), quiz.student());

        assertThat(created.status()).isEqualTo(201);
        assertThat(resumed.status()).isEqualTo(200);
        assertThat(resumed.<String>at("$.attemptId")).isEqualTo(created.<String>at("$.attemptId"));
    }

    @Test
    void aSubmitJustAfterTheDeadlineIsAcceptedButOneBeyondTheGraceIsRefused() throws Exception {
        Quiz quiz = seedGradedQuiz();
        UUID choice = seedQuestion(quiz.assessment(), 1, "MULTIPLE_CHOICE", "A", "2.00");
        UUID inGrace = seedOpenAttempt(quiz.assessment(), quiz.student(), 5);
        UUID beyondGrace = seedOpenAttempt(quiz.assessment(), quiz.student(), 300);

        Reply accepted = submit(inGrace, quiz.student(), answers(choice, "A"));
        Reply refused = submit(beyondGrace, quiz.student(), answers(choice, "A"));

        assertThat(accepted.status()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT status FROM assessment_attempts WHERE id = ?", String.class, inGrace))
                .isEqualTo("GRADED");
        assertThat(refused.status()).isEqualTo(409);
        assertThat(refused.code()).isEqualTo("ATTEMPT_EXPIRED");
    }

    @Test
    void theGradingListShowsSubmittedAttemptsBeforeAttemptsStillInProgress() throws Exception {
        Quiz quiz = seedGradedQuiz();
        seedQuestion(quiz.assessment(), 1, "MULTIPLE_CHOICE", "A", "2.00");
        UUID open = seedOpenAttempt(quiz.assessment(), quiz.student(), -1);
        UUID submitted = UUID.randomUUID();
        jdbc.update("INSERT INTO assessment_attempts (id, assessment_id, student_id, status, score, submitted_at) "
                + "VALUES (?, ?, ?, 'SUBMITTED', 0, now() - interval '1 day')", submitted, quiz.assessment(),
                quiz.student());

        Reply list = call(get("/api/v1/assessments/{id}/attempts", quiz.assessment()), quiz.owner());

        assertThat(list.status()).isEqualTo(200);
        assertThat(list.<List<String>>at("$.content[*].attemptId")).containsExactly(submitted.toString(),
                open.toString());
    }
}
