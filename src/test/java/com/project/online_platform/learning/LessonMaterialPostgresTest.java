package com.project.online_platform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.project.online_platform.support.HttpPostgresTestBase;

/**
 * FR-LRN-05 over the real HTTP layer and PostgreSQL: the lesson page returns the URL and text the instructor stored
 * through the Course endpoints, but only to a learner who is enrolled, and never through the other learning reads.
 */
@AutoConfigureMockMvc
class LessonMaterialPostgresTest extends HttpPostgresTestBase {

    private static final String VIDEO_URL = "https://cdn.example.test/lesson-material-video.mp4";
    private static final String DOC_URL = "https://docs.example.test/lesson-material-guide.pdf";
    private static final String TEXT_BODY = "lesson-material-body line one\nline two";

    private record Fixture(UUID owner, UUID learner, UUID course, UUID video, UUID text, UUID document) {
    }

    private MockHttpServletResponse call(MockHttpServletRequestBuilder req) throws Exception {
        return mvc.perform(req).andReturn().getResponse();
    }

    private String create(UUID owner, UUID course, String path, String json) throws Exception {
        MockHttpServletResponse r = call(post("/api/v1/instructor/courses/{c}/sections" + path, course)
                .header(HttpHeaders.AUTHORIZATION, bearer(owner)).contentType(MediaType.APPLICATION_JSON).content(json));
        assertThat(r.getStatus()).as("authoring %s: %s", path, r.getContentAsString()).isEqualTo(201);
        return JsonPath.read(r.getContentAsString(), "$.id");
    }

    /** The owner writes the lessons through the Course API while the course is a draft; then it is published. */
    private Fixture authorAndPublish() throws Exception {
        UUID owner = seedUser();
        UUID learner = seedUser();
        UUID course = seedCourse(owner);
        jdbc.update("UPDATE courses SET status = 'DRAFT' WHERE id = ?", course);
        String section = create(owner, course, "", "{\"title\":\"Chapter 1\"}");
        String base = "/" + section + "/lessons";
        UUID video = UUID.fromString(create(owner, course, base, "{\"title\":\"Video\",\"contentType\":\"VIDEO\","
                + "\"contentUrl\":\"" + VIDEO_URL + "\",\"durationSeconds\":120}"));
        UUID text = UUID.fromString(create(owner, course, base, "{\"title\":\"Text\",\"contentType\":\"TEXT\","
                + "\"content\":\"lesson-material-body line one\\nline two\"}"));
        UUID document = UUID.fromString(create(owner, course, base, "{\"title\":\"Doc\",\"contentType\":\"DOCUMENT\","
                + "\"contentUrl\":\"" + DOC_URL + "\",\"content\":\"summary text\"}"));
        // The Course module freezes a published course, so what was stored above is what learners will read.
        jdbc.update("UPDATE courses SET status = 'PUBLISHED', published_at = now() WHERE id = ?", course);
        enrol(learner, course);
        return new Fixture(owner, learner, course, video, text, document);
    }

    private MockHttpServletResponse open(String token, UUID course, UUID lesson) throws Exception {
        var req = get("/api/v1/learning/courses/{c}/lessons/{l}", course, lesson);
        return call(token == null ? req : req.header(HttpHeaders.AUTHORIZATION, token));
    }

    @Test
    void anEnrolledLearnerReadsTheUrlAndTextTheInstructorStored() throws Exception {
        Fixture f = authorAndPublish();

        String video = open(bearer(f.learner()), f.course(), f.video()).getContentAsString();
        String text = open(bearer(f.learner()), f.course(), f.text()).getContentAsString();
        String doc = open(bearer(f.learner()), f.course(), f.document()).getContentAsString();

        assertThat(JsonPath.<String>read(video, "$.contentUrl")).isEqualTo(VIDEO_URL);
        assertThat(JsonPath.<String>read(video, "$.type")).isEqualTo("VIDEO");
        assertThat(JsonPath.<String>read(text, "$.content")).isEqualTo(TEXT_BODY);
        assertThat(JsonPath.<String>read(doc, "$.contentUrl")).isEqualTo(DOC_URL);
        assertThat(JsonPath.<String>read(doc, "$.content")).isEqualTo("summary text");
    }

    @Test
    void aLessonWithoutMaterialReturnsExplicitNulls() throws Exception {
        Fixture f = authorAndPublish();
        UUID section = jdbc.queryForObject("SELECT id_section FROM lessons WHERE id = ?", UUID.class, f.video());
        UUID bare = UUID.randomUUID();
        jdbc.update("INSERT INTO lessons (id, id_section, title, content_type, position) VALUES (?, ?, 'Bare', 'TEXT', 9)",
                bare, section);

        String body = open(bearer(f.learner()), f.course(), bare).getContentAsString();

        assertThat(JsonPath.<Object>read(body, "$.contentUrl")).isNull();
        assertThat(JsonPath.<Object>read(body, "$.content")).isNull();
    }

    @Test
    void aUserWhoIsNotEnrolledGets403AndSeesNoMaterial() throws Exception {
        Fixture f = authorAndPublish();
        UUID stranger = seedUser();

        // The owner is not a learner of the course either: authoring a lesson does not grant studying it.
        for (UUID caller : new UUID[] { stranger, f.owner() }) {
            MockHttpServletResponse r = open(bearer(caller), f.course(), f.video());
            assertThat(r.getStatus()).isEqualTo(403);
            assertThat(JsonPath.<String>read(r.getContentAsString(), "$.code")).isEqualTo("NOT_ENROLLED");
            assertThat(r.getContentAsString()).doesNotContain(VIDEO_URL).doesNotContain("contentUrl");
        }
    }

    @Test
    void aGuestGets401AndSeesNoMaterial() throws Exception {
        Fixture f = authorAndPublish();

        MockHttpServletResponse r = open(null, f.course(), f.text());

        assertThat(r.getStatus()).isEqualTo(401);
        assertThat(r.getContentAsString()).doesNotContain("lesson-material");
    }

    @Test
    void aLessonOfAnotherCourseIsNotFoundAndItsMaterialStaysHidden() throws Exception {
        Fixture mine = authorAndPublish();
        Fixture other = authorAndPublish();

        MockHttpServletResponse r = open(bearer(mine.learner()), mine.course(), other.video());

        assertThat(r.getStatus()).isEqualTo(404);
        assertThat(r.getContentAsString()).doesNotContain(VIDEO_URL);
    }

    @Test
    void outlineResumeAndProgressNeverCarryLessonMaterial() throws Exception {
        Fixture f = authorAndPublish();

        for (String path : new String[] { "outline", "resume", "progress" }) {
            MockHttpServletResponse r = call(get("/api/v1/learning/courses/{c}/" + path, f.course())
                    .header(HttpHeaders.AUTHORIZATION, bearer(f.learner())));
            assertThat(r.getStatus()).as(path).isEqualTo(200);
            assertThat(r.getContentAsString()).as(path).doesNotContain(VIDEO_URL).doesNotContain(DOC_URL)
                    .doesNotContain("lesson-material-body").doesNotContain("contentUrl");
        }
    }
}
