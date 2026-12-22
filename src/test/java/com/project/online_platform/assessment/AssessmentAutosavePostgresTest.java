package com.project.online_platform.assessment;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import com.project.online_platform.support.ConcurrentRunner;
import com.project.online_platform.support.ConcurrentRunner.Outcome;

/**
 * Autosave of an attempt's draft answers against the real HTTP layer and PostgreSQL. New feature: before it, the
 * {@code savedAnswer} of the resume response was always empty because answers were only stored by submit.
 */
@AutoConfigureMockMvc
class AssessmentAutosavePostgresTest extends AssessmentHttpTestBase {

    private record Fixture(Quiz quiz, UUID choice, UUID essay, UUID attempt) {
    }

    private Fixture fixture() throws Exception {
        Quiz quiz = seedGradedQuiz();
        UUID choice = seedQuestion(quiz.assessment(), 1, "MULTIPLE_CHOICE", "A", "2.00");
        UUID essay = seedQuestion(quiz.assessment(), 2, "ESSAY", null, "5.00");
        UUID attempt = UUID.fromString(start(quiz.assessment(), quiz.student()).at("$.attemptId"));
        return new Fixture(quiz, choice, essay, attempt);
    }

    @Test
    void autosaveStoresTheDraftAndResumeReturnsItAsSavedAnswerWithoutTheKey() throws Exception {
        Fixture f = fixture();

        Reply saved = autosave(f.attempt(), f.quiz().student(), 0, answers(f.choice(), "B", f.essay(), "draft text"));

        assertThat(saved.status()).isEqualTo(200);
        assertThat(saved.<Integer>at("$.revision")).isEqualTo(1);
        assertThat(saved.<String>at("$.savedAt")).isNotBlank();
        Reply resumed = resume(f.attempt(), f.quiz().student());
        assertThat(resumed.<Integer>at("$.draftRevision")).isEqualTo(1);
        assertThat(resumed.<String>at("$.questions[0].savedAnswer")).isEqualTo("B");
        assertThat(resumed.<String>at("$.questions[1].savedAnswer")).isEqualTo("draft text");
        assertThat(resumed.body()).doesNotContain("correctAnswer");
        // A draft is not a submission: no answer row and no score exist yet.
        assertThat(count("SELECT count(*) FROM attempt_answers WHERE attempt_id = ?", f.attempt())).isZero();
    }

    @Test
    void aStaleRevisionIsRefusedWithTheCurrentRevisionAndKeepsTheStoredDraft() throws Exception {
        Fixture f = fixture();
        assertThat(autosave(f.attempt(), f.quiz().student(), 0, answers(f.choice(), "A")).status()).isEqualTo(200);

        Reply stale = autosave(f.attempt(), f.quiz().student(), 0, answers(f.choice(), "B"));

        assertThat(stale.status()).isEqualTo(409);
        assertThat(stale.code()).isEqualTo("DRAFT_REVISION_CONFLICT");
        assertThat(stale.<Integer>at("$.currentRevision")).isEqualTo(1);
        assertThat(resume(f.attempt(), f.quiz().student()).<String>at("$.questions[0].savedAnswer")).isEqualTo("A");
    }

    @Test
    void twoSimultaneousAutosavesWithTheSameRevisionStoreExactlyOneOfThem() {
        Fixture f = unchecked(this::fixture);

        List<Outcome<Reply>> outcomes = ConcurrentRunner.run(List.of(
                () -> autosave(f.attempt(), f.quiz().student(), 0, answers(f.choice(), "A")),
                () -> autosave(f.attempt(), f.quiz().student(), 0, answers(f.choice(), "B"))), TIMEOUT);

        outcomes.forEach(o -> assertThat(o.succeeded()).as("autosave: %s", o.error()).isTrue());
        assertThat(outcomes.stream().map(o -> o.value().status()).sorted().toList()).containsExactly(200, 409);
        outcomes.stream().filter(o -> o.value().status() == 409)
                .forEach(o -> assertThat(o.value().code()).isEqualTo("DRAFT_REVISION_CONFLICT"));
        assertThat(jdbc.queryForObject("SELECT draft_revision FROM assessment_attempts WHERE id = ?", Integer.class,
                f.attempt())).isEqualTo(1);
    }

    @Test
    void submitUsesTheDraftForQuestionsNotInTheRequestAndTheRequestWinsOtherwise() throws Exception {
        Fixture f = fixture();
        assertThat(autosave(f.attempt(), f.quiz().student(), 0, answers(f.choice(), "B", f.essay(), "draft essay"))
                .status()).isEqualTo(200);

        Reply submitted = submit(f.attempt(), f.quiz().student(), answers(f.choice(), "A"));

        assertThat(submitted.status()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT answer_text FROM attempt_answers WHERE attempt_id = ? AND "
                + "question_id = ?", String.class, f.attempt(), f.choice())).isEqualTo("A");
        assertThat(jdbc.queryForObject("SELECT answer_text FROM attempt_answers WHERE attempt_id = ? AND "
                + "question_id = ?", String.class, f.attempt(), f.essay())).isEqualTo("draft essay");
        assertThat(jdbc.queryForObject("SELECT score FROM assessment_attempts WHERE id = ?", java.math.BigDecimal.class,
                f.attempt())).isEqualByComparingTo("2.00");
    }

    @Test
    void autosaveIsRefusedForAnotherStudentASubmittedAttemptAndAnUnknownOrRepeatedQuestion() throws Exception {
        Fixture f = fixture();
        UUID stranger = seedUser();
        enrol(stranger, f.quiz().course());

        assertThat(autosave(f.attempt(), stranger, 0, answers(f.choice(), "A")).code()).isEqualTo("FORBIDDEN_ATTEMPT");
        assertThat(autosave(f.attempt(), f.quiz().student(), 0, answers(UUID.randomUUID(), "A")).code())
                .isEqualTo("INVALID_QUESTION");
        assertThat(autosave(f.attempt(), f.quiz().student(), 0, answers(f.choice(), "A", f.choice(), "B")).code())
                .isEqualTo("DUPLICATE_QUESTION_ANSWER");
        assertThat(submit(f.attempt(), f.quiz().student(), answers(f.choice(), "A")).status()).isEqualTo(200);
        Reply afterSubmit = autosave(f.attempt(), f.quiz().student(), 0, answers(f.choice(), "B"));
        assertThat(afterSubmit.status()).isEqualTo(409);
        assertThat(afterSubmit.code()).isEqualTo("ATTEMPT_NOT_IN_PROGRESS");
        assertThat(jdbc.queryForObject("SELECT draft_revision FROM assessment_attempts WHERE id = ?", Integer.class,
                f.attempt())).isZero();
    }

    @Test
    void autosaveIsRefusedOnceTheGracePeriodAfterTheDeadlineHasPassed() throws Exception {
        Quiz quiz = seedGradedQuiz();
        UUID choice = seedQuestion(quiz.assessment(), 1, "MULTIPLE_CHOICE", "A", "2.00");
        UUID withinGrace = seedOpenAttempt(quiz.assessment(), quiz.student(), 5);

        assertThat(autosave(withinGrace, quiz.student(), 0, answers(choice, "A")).status()).isEqualTo(200);
        jdbc.update("UPDATE assessment_attempts SET deadline_at = now() - interval '10 minutes' WHERE id = ?",
                withinGrace);
        Reply late = autosave(withinGrace, quiz.student(), 1, answers(choice, "B"));

        assertThat(late.status()).isEqualTo(409);
        assertThat(late.code()).isEqualTo("ATTEMPT_EXPIRED");
    }
}
