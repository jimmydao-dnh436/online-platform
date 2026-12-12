package com.project.online_platform.accessibility;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

import com.jayway.jsonpath.JsonPath;
import com.project.online_platform.support.ConcurrentRunner;
import com.project.online_platform.support.ConcurrentRunner.Outcome;
import com.project.online_platform.support.HttpPostgresTestBase;

/**
 * Two devices that save preferences from the same starting revision: the second write must be refused instead of
 * silently overwriting the first. A request without {@code expectedRevision} keeps the old last-write-wins behaviour.
 */
@AutoConfigureMockMvc
class PreferenceRevisionPostgresTest extends HttpPostgresTestBase {

    private MockHttpServletResponse save(UUID user, int fontScale, Integer expectedRevision) throws Exception {
        String revision = expectedRevision == null ? "" : ",\"expectedRevision\":" + expectedRevision;
        String body = "{\"fontScale\":" + fontScale + ",\"theme\":\"DARK\",\"highContrast\":true" + revision + "}";
        return mvc.perform(put("/api/v1/me/preferences").header(HttpHeaders.AUTHORIZATION, bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse();
    }

    private int storedFontScale(UUID user) {
        return jdbc.queryForObject("SELECT font_scale FROM user_preferences WHERE user_id = ?", Integer.class, user);
    }

    @Test
    void theSecondDeviceWithAStaleRevisionGets409AndTheFirstWriteSurvives() throws Exception {
        UUID user = seedUser();
        assertThat(save(user, 100, null).getStatus()).isEqualTo(200); // revision 1, read by both devices

        assertThat(save(user, 110, 1).getStatus()).isEqualTo(200);    // device A: revision 1 -> 2
        MockHttpServletResponse stale = save(user, 140, 1);           // device B still holds revision 1

        assertThat(stale.getStatus()).isEqualTo(409);
        assertThat(JsonPath.<String>read(stale.getContentAsString(), "$.code")).isEqualTo("PREFERENCES_REVISION_CONFLICT");
        assertThat(JsonPath.<Integer>read(stale.getContentAsString(), "$.currentRevision")).isEqualTo(2);
        assertThat(storedFontScale(user)).isEqualTo(110);
    }

    @Test
    void aMatchingRevisionIsAcceptedAndAdvancesTheRevisionByOne() throws Exception {
        UUID user = seedUser();
        save(user, 100, null);

        MockHttpServletResponse ok = save(user, 120, 1);

        assertThat(ok.getStatus()).isEqualTo(200);
        assertThat(JsonPath.<Integer>read(ok.getContentAsString(), "$.revision")).isEqualTo(2);
    }

    @Test
    void aFirstWriteMustExpectRevisionZeroBecauseNothingIsStoredYet() throws Exception {
        UUID user = seedUser();

        assertThat(save(user, 120, 3).getStatus()).isEqualTo(409);
        assertThat(count("SELECT count(*) FROM user_preferences WHERE user_id = ?", user)).isZero();
        assertThat(save(user, 120, 0).getStatus()).isEqualTo(200);
    }

    @Test
    void aRequestWithoutExpectedRevisionStillOverwritesLikeBefore() throws Exception {
        UUID user = seedUser();
        save(user, 100, null);
        save(user, 110, null);

        assertThat(save(user, 130, null).getStatus()).isEqualTo(200);
        assertThat(storedFontScale(user)).isEqualTo(130);
    }

    @Test
    void twoWritesAtTheSameTimeFromTheSameRevisionLetExactlyOneWin() {
        UUID user = seedUser();
        List<Outcome<Integer>> outcomes = ConcurrentRunner.run(List.of(
                () -> save(user, 110, 0).getStatus(), () -> save(user, 140, 0).getStatus()), TIMEOUT);

        outcomes.forEach(o -> assertThat(o.succeeded()).as("put: %s", o.error()).isTrue());
        assertThat(outcomes.stream().map(Outcome::value).sorted().toList()).containsExactly(200, 409);
        assertThat(count("SELECT revision FROM user_preferences WHERE user_id = ?", user)).isEqualTo(1);
    }

    @Test
    void readingTheCurrentRevisionGivesTheValueTheClientShouldSendBack() throws Exception {
        UUID user = seedUser();
        save(user, 100, null);
        String body = mvc.perform(get("/api/v1/me/preferences").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<Integer>read(body, "$.revision")).isEqualTo(1);
    }
}
