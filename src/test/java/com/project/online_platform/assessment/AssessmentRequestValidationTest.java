package com.project.online_platform.assessment;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.project.online_platform.assessment.dto.CreateQuestionRequest;
import com.project.online_platform.assessment.dto.GradeEssayRequest;
import com.project.online_platform.assessment.dto.SubmitAttemptRequest;
import com.project.online_platform.assessment.model.QuestionType;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

/**
 * Bean Validation limits of the Assessment request bodies. They are checked here with the real validator because the
 * limits exist to stop values that the database columns (NUMERIC(6,2), unbounded TEXT) would either reject with a
 * 500 or accept without any bound. The mapping of a violation to 400 VALIDATION_ERROR is the shared handler's job.
 */
class AssessmentRequestValidationTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    private static Set<String> invalidPaths(Object request) {
        Set<ConstraintViolation<Object>> violations = VALIDATOR.validate(request);
        return violations.stream().map(v -> v.getPropertyPath().toString())
                .collect(java.util.stream.Collectors.toSet());
    }

    private static CreateQuestionRequest question(int order, String points) {
        return new CreateQuestionRequest(order, QuestionType.ESSAY, "Explain", null, null, null, new BigDecimal(points));
    }

    @Test
    void aWellFormedQuestionHasNoViolation() {
        assertThat(invalidPaths(question(1, "9999.99"))).isEmpty();
        assertThat(invalidPaths(question(1, "0.01"))).isEmpty();
    }

    @Test
    void questionPointsMustFitTheColumnAndTwoDecimals() {
        assertThat(invalidPaths(question(1, "10000.00"))).containsExactly("points");
        assertThat(invalidPaths(question(1, "1.005"))).containsExactly("points");
        assertThat(invalidPaths(question(1, "0.00"))).containsExactly("points");
    }

    @Test
    void questionOrderMustBePositive() {
        assertThat(invalidPaths(question(0, "1.00"))).containsExactly("questionOrder");
        assertThat(invalidPaths(question(-3, "1.00"))).containsExactly("questionOrder");
    }

    @Test
    void anAnswerTextIsLimitedToTwentyThousandCharacters() {
        UUID question = UUID.randomUUID();
        SubmitAttemptRequest atLimit = new SubmitAttemptRequest(List.of(
                new SubmitAttemptRequest.AnswerItem(question, "x".repeat(20_000))));
        SubmitAttemptRequest tooLong = new SubmitAttemptRequest(List.of(
                new SubmitAttemptRequest.AnswerItem(question, "x".repeat(20_001))));

        assertThat(invalidPaths(atLimit)).isEmpty();
        assertThat(invalidPaths(tooLong)).containsExactly("answers[0].answerText");
    }

    @Test
    void aSubmissionIsLimitedToFiveHundredAnswers() {
        SubmitAttemptRequest atLimit = new SubmitAttemptRequest(Collections.nCopies(500,
                new SubmitAttemptRequest.AnswerItem(UUID.randomUUID(), "a")));
        SubmitAttemptRequest tooMany = new SubmitAttemptRequest(Collections.nCopies(501,
                new SubmitAttemptRequest.AnswerItem(UUID.randomUUID(), "a")));

        assertThat(invalidPaths(atLimit)).isEmpty();
        assertThat(invalidPaths(tooMany)).containsExactly("answers");
    }

    @Test
    void gradingFeedbackAndPointsAreBounded() {
        UUID question = UUID.randomUUID();
        GradeEssayRequest ok = new GradeEssayRequest(0L, List.of(
                new GradeEssayRequest.QuestionGrade(question, new BigDecimal("9999.99"), "f".repeat(5000))));
        GradeEssayRequest longFeedback = new GradeEssayRequest(0L, List.of(
                new GradeEssayRequest.QuestionGrade(question, BigDecimal.ONE, "f".repeat(5001))));
        GradeEssayRequest tooPrecise = new GradeEssayRequest(0L, List.of(
                new GradeEssayRequest.QuestionGrade(question, new BigDecimal("1.234"), null)));
        GradeEssayRequest tooBig = new GradeEssayRequest(0L, List.of(
                new GradeEssayRequest.QuestionGrade(question, new BigDecimal("10000"), null)));

        assertThat(invalidPaths(ok)).isEmpty();
        assertThat(invalidPaths(longFeedback)).containsExactly("grades[0].instructorFeedback");
        assertThat(invalidPaths(tooPrecise)).containsExactly("grades[0].earnedPoints");
        assertThat(invalidPaths(tooBig)).containsExactly("grades[0].earnedPoints");
    }
}
