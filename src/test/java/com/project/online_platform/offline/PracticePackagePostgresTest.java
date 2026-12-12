package com.project.online_platform.offline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;

import com.jayway.jsonpath.JsonPath;
import com.project.online_platform.support.HttpPostgresTestBase;

/**
 * Locks the decided behaviour of {@code GET /api/v1/offline/practice-packages/{id}}: the package deliberately contains
 * the correct answers (the device grades a PRACTICE attempt itself while offline), so the only protection is WHO may
 * download it. It is given to an enrolled learner for a PUBLISHED PRACTICE assessment and to nobody else.
 */
@AutoConfigureMockMvc
class PracticePackagePostgresTest extends HttpPostgresTestBase {

    private MockHttpServletResponse download(UUID caller, UUID assessment) throws Exception {
        return mvc.perform(get("/api/v1/offline/practice-packages/{id}", assessment)
                .header(HttpHeaders.AUTHORIZATION, bearer(caller))).andReturn().getResponse();
    }

    private record Fixture(UUID owner, UUID student, UUID course, UUID practice) {
    }

    private Fixture fixture() {
        UUID owner = seedUser();
        UUID student = seedUser();
        UUID course = seedCourse(owner);
        enrol(student, course);
        UUID practice = seedAssessment(course, owner, "PRACTICE", null, null);
        seedQuestion(practice, 1, "MULTIPLE_CHOICE", "B", "10.00");
        return new Fixture(owner, student, course, practice);
    }

    @Test
    void anEnrolledLearnerDownloadsAPublishedPracticePackageThatContainsTheAnswers() throws Exception {
        Fixture f = fixture();

        MockHttpServletResponse r = download(f.student(), f.practice());

        assertThat(r.getStatus()).isEqualTo(200);
        assertThat(JsonPath.<String>read(r.getContentAsString(), "$.questions[0].correctAnswer")).isEqualTo("B");
        assertThat(JsonPath.<String>read(r.getContentAsString(), "$.mode")).isEqualTo("PRACTICE");
    }

    @Test
    void aUserWhoIsNotEnrolledIsRefusedAndReceivesNoAnswer() throws Exception {
        Fixture f = fixture();

        MockHttpServletResponse r = download(seedUser(), f.practice());

        assertThat(r.getStatus()).isEqualTo(403);
        assertThat(r.getContentAsString()).doesNotContain("correctAnswer");
    }

    @Test
    void aGradedAssessmentIsNeverPackagedForOfflineUse() throws Exception {
        Fixture f = fixture();
        UUID graded = seedAssessment(f.course(), f.owner(), "GRADED", null, null);
        seedQuestion(graded, 1, "MULTIPLE_CHOICE", "A", "10.00");

        MockHttpServletResponse r = download(f.student(), graded);

        assertThat(r.getStatus()).isBetween(400, 499);
        assertThat(r.getContentAsString()).doesNotContain("correctAnswer");
    }

    @Test
    void anUnpublishedPracticeAssessmentIsNotPackagedEvenForAnEnrolledLearner() throws Exception {
        Fixture f = fixture();
        jdbc.update("UPDATE assessments SET status = 'DRAFT' WHERE id = ?", f.practice());

        MockHttpServletResponse r = download(f.student(), f.practice());

        assertThat(r.getStatus()).isBetween(400, 499);
        assertThat(r.getContentAsString()).doesNotContain("correctAnswer");
    }
}
