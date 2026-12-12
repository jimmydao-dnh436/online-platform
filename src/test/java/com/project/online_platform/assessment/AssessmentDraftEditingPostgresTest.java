package com.project.online_platform.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;

import com.project.online_platform.support.ConcurrentRunner;
import com.project.online_platform.support.ConcurrentRunner.Outcome;

/** Editing, deleting and reading a DRAFT assessment as its author, on real PostgreSQL. New feature. */
@AutoConfigureMockMvc
class AssessmentDraftEditingPostgresTest extends AssessmentHttpTestBase {

    private record Draft(UUID owner, UUID course, UUID assessment, UUID q1, UUID q2) {
    }

    private Reply json(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            UUID caller, String body) throws Exception {
        return call(request.contentType(MediaType.APPLICATION_JSON).content(body), caller);
    }

    private Draft draft() throws Exception {
        UUID owner = seedUser();
        UUID course = seedCourse(owner);
        Reply created = json(post("/api/v1/courses/{id}/assessments", course), owner,
                "{\"title\":\"Quiz\",\"mode\":\"GRADED\",\"maxAttempts\":2,\"timeLimitMinutes\":20}");
        UUID assessment = UUID.fromString(created.at("$.id"));
        Reply first = json(post("/api/v1/assessments/{id}/questions", assessment), owner,
                "{\"questionOrder\":1,\"questionType\":\"MULTIPLE_CHOICE\",\"content\":\"Pick\","
                        + "\"optionsJson\":\"[\\\"A\\\",\\\"B\\\"]\",\"correctAnswer\":\"A\",\"points\":2.00}");
        Reply second = json(post("/api/v1/assessments/{id}/questions", assessment), owner,
                "{\"questionOrder\":2,\"questionType\":\"ESSAY\",\"content\":\"Explain\",\"points\":3.00}");
        return new Draft(owner, course, assessment, UUID.fromString(first.<List<String>>at("$.questions[*].id").get(0)),
                UUID.fromString(second.<List<String>>at("$.questions[*].id").get(1)));
    }

    private BigDecimal total(UUID assessment) {
        return jdbc.queryForObject("SELECT total_points FROM assessments WHERE id = ?", BigDecimal.class, assessment);
    }

    @Test
    void theAuthoringViewShowsEveryQuestionWithItsKeyInOrderToTheOwnerOnly() throws Exception {
        Draft d = draft();
        UUID student = seedUser();
        enrol(student, d.course());

        Reply view = call(get("/api/v1/assessments/{id}/authoring", d.assessment()), d.owner());

        assertThat(view.status()).isEqualTo(200);
        assertThat(view.<List<Integer>>at("$.questions[*].questionOrder")).containsExactly(1, 2);
        assertThat(view.<String>at("$.questions[0].correctAnswer")).isEqualTo("A");
        assertThat(call(get("/api/v1/assessments/{id}/authoring", d.assessment()), student).status()).isEqualTo(403);
    }

    @Test
    void patchingAnAssessmentChangesOnlyTheGivenFieldsAndNeverTheMode() throws Exception {
        Draft d = draft();

        Reply patched = json(patch("/api/v1/assessments/{id}", d.assessment()), d.owner(),
                "{\"title\":\"Renamed\",\"maxAttempts\":5,\"mode\":\"PRACTICE\"}");

        assertThat(patched.status()).isEqualTo(200);
        assertThat(jdbc.queryForMap("SELECT title, max_attempts, time_limit_minutes, mode FROM assessments WHERE id = ?",
                d.assessment())).containsEntry("title", "Renamed").containsEntry("max_attempts", 5)
                .containsEntry("time_limit_minutes", 20).containsEntry("mode", "GRADED");
    }

    @Test
    void patchingAQuestionUpdatesItAndRecalculatesTheTotalButKeepsTheTypeRules() throws Exception {
        Draft d = draft();

        Reply patched = json(patch("/api/v1/assessments/{a}/questions/{q}", d.assessment(), d.q2()), d.owner(),
                "{\"points\":4.50,\"content\":\"Explain more\"}");
        Reply essayWithKey = json(patch("/api/v1/assessments/{a}/questions/{q}", d.assessment(), d.q2()), d.owner(),
                "{\"correctAnswer\":\"x\"}");
        Reply duplicateOrder = json(patch("/api/v1/assessments/{a}/questions/{q}", d.assessment(), d.q2()), d.owner(),
                "{\"questionOrder\":1}");
        Reply tooLarge = json(patch("/api/v1/assessments/{a}/questions/{q}", d.assessment(), d.q2()), d.owner(),
                "{\"points\":9999.00}");

        assertThat(patched.status()).isEqualTo(200);
        assertThat(total(d.assessment())).isEqualByComparingTo("6.50");
        assertThat(essayWithKey.code()).isEqualTo("INVALID_CORRECT_ANSWER");
        assertThat(duplicateOrder.code()).isEqualTo("DUPLICATE_QUESTION_ORDER");
        assertThat(tooLarge.code()).isEqualTo("TOTAL_POINTS_TOO_LARGE");
        assertThat(total(d.assessment())).isEqualByComparingTo("6.50");
    }

    @Test
    void deletingAQuestionRemovesItAndRecalculatesTheTotal() throws Exception {
        Draft d = draft();

        Reply deleted = call(delete("/api/v1/assessments/{a}/questions/{q}", d.assessment(), d.q1()), d.owner());

        assertThat(deleted.status()).isEqualTo(204);
        assertThat(count("SELECT count(*) FROM assessment_questions WHERE assessment_id = ?", d.assessment()))
                .isEqualTo(1);
        assertThat(total(d.assessment())).isEqualByComparingTo("3.00");
        assertThat(call(delete("/api/v1/assessments/{a}/questions/{q}", d.assessment(), d.q1()), d.owner()).status())
                .isEqualTo(404);
    }

    @Test
    void aPublishedAssessmentCannotBeEditedAnymore() throws Exception {
        Draft d = draft();
        assertThat(call(post("/api/v1/assessments/{id}/publish", d.assessment()), d.owner()).status()).isEqualTo(200);

        Reply assessment = json(patch("/api/v1/assessments/{id}", d.assessment()), d.owner(), "{\"title\":\"x\"}");
        Reply question = json(patch("/api/v1/assessments/{a}/questions/{q}", d.assessment(), d.q1()), d.owner(),
                "{\"points\":1}");
        Reply removal = call(delete("/api/v1/assessments/{a}/questions/{q}", d.assessment(), d.q1()), d.owner());

        assertThat(List.of(assessment.code(), question.code(), removal.code())).containsOnly("ASSESSMENT_LOCKED");
        assertThat(total(d.assessment())).isEqualByComparingTo("5.00");
    }

    @Test
    void simultaneousEditsOfTwoQuestionsLeaveATotalEqualToTheSumOfTheStoredPoints() throws Exception {
        Draft d = draft();

        List<Outcome<Reply>> outcomes = ConcurrentRunner.run(List.of(
                () -> json(patch("/api/v1/assessments/{a}/questions/{q}", d.assessment(), d.q1()), d.owner(),
                        "{\"points\":7.00}"),
                () -> json(patch("/api/v1/assessments/{a}/questions/{q}", d.assessment(), d.q2()), d.owner(),
                        "{\"points\":8.00}")), TIMEOUT);

        outcomes.forEach(o -> assertThat(o.succeeded() && o.value().status() == 200).as("edit: %s", o).isTrue());
        assertThat(total(d.assessment())).isEqualByComparingTo("15.00");
    }
}
