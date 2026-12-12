package com.project.online_platform.accessibility;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import com.jayway.jsonpath.JsonPath;
import com.project.online_platform.support.ConcurrentRunner;
import com.project.online_platform.support.ConcurrentRunner.Outcome;
import com.project.online_platform.support.HttpPostgresTestBase;

/**
 * Real PostgreSQL behind the real HTTP layer for {@code /api/v1/me/preferences}. The write is one
 * {@code INSERT ... ON CONFLICT DO UPDATE}, so what these tests prove is that the very first requests of a new user,
 * which race on the missing row, do not fail, do not create a second row, and count the revision exactly.
 */
@AutoConfigureMockMvc
class PreferencePostgresTest extends HttpPostgresTestBase {

    /** Status and body of one call. */
    private record Reply(int status, String body) {
        int revision() {
            return JsonPath.read(body, "$.revision");
        }
    }

    private Reply call(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, UUID user)
            throws Exception {
        var response = mvc.perform(request.header(HttpHeaders.AUTHORIZATION, bearer(user))).andReturn().getResponse();
        return new Reply(response.getStatus(), response.getContentAsString());
    }

    private Reply getPreferences(UUID user) throws Exception {
        return call(get("/api/v1/me/preferences"), user);
    }

    private Reply putPreferences(UUID user, String body) throws Exception {
        return call(put("/api/v1/me/preferences").contentType(MediaType.APPLICATION_JSON).content(body), user);
    }

    private int rows(UUID user) {
        return count("SELECT count(*) FROM user_preferences WHERE user_id = ?", user);
    }

    private static final String VALID = "{\"fontScale\":120,\"theme\":\"DARK\",\"highContrast\":true}";

    @Test
    void twoFirstReadsAtTheSameTimeBothReturnTheDefaultsAndCreateNoRow() {
        UUID user = seedUser();

        List<Outcome<Reply>> outcomes = ConcurrentRunner.repeat(2, () -> getPreferences(user), TIMEOUT);

        outcomes.forEach(o -> assertThat(o.succeeded()).as("get: %s", o.error()).isTrue());
        assertThat(outcomes).allSatisfy(o -> {
            assertThat(o.value().status()).isEqualTo(200);
            assertThat(o.value().revision()).isZero();
        });
        // Reading never stores anything, so there is no row that two first readers could duplicate.
        assertThat(rows(user)).isZero();
    }

    @Test
    void twoFirstWritesAtTheSameTimeBothSucceedStoreOneRowAndEndAtRevisionTwo() {
        UUID user = seedUser();

        List<Outcome<Reply>> outcomes = ConcurrentRunner.repeat(2, () -> putPreferences(user, VALID), TIMEOUT);

        outcomes.forEach(o -> assertThat(o.succeeded()).as("put: %s", o.error()).isTrue());
        assertThat(outcomes).allSatisfy(o -> assertThat(o.value().status()).isEqualTo(200));
        // The first write inserts the row at revision 1, the second one updates it to revision 2.
        assertThat(outcomes.stream().map(o -> o.value().revision()).sorted().toList()).containsExactly(1, 2);
        assertThat(rows(user)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT revision FROM user_preferences WHERE user_id = ?", Integer.class, user))
                .isEqualTo(2);
    }

    @Test
    void aReadRacingWithTheFirstWriteNeverFails() {
        UUID user = seedUser();

        List<Outcome<Reply>> outcomes = ConcurrentRunner.run(List.of(
                () -> getPreferences(user), () -> putPreferences(user, VALID)), TIMEOUT);

        outcomes.forEach(o -> assertThat(o.succeeded()).as("call: %s", o.error()).isTrue());
        assertThat(outcomes).allSatisfy(o -> assertThat(o.value().status()).isEqualTo(200));
        assertThat(rows(user)).isEqualTo(1);
    }

    @Test
    void writesAfterTheFirstIncrementTheRevisionByOneEach() throws Exception {
        UUID user = seedUser();

        assertThat(putPreferences(user, VALID).revision()).isEqualTo(1);
        assertThat(putPreferences(user, VALID).revision()).isEqualTo(2);
        assertThat(call(post("/api/v1/me/preferences/reset"), user).revision()).isEqualTo(3);
        assertThat(getPreferences(user).revision()).isEqualTo(3);
    }

    @Test
    void aWriteMissingAFieldOrOutOfRangeIsRefusedWith400AndStoresNothing() throws Exception {
        UUID user = seedUser();

        for (String body : List.of(
                "{\"theme\":\"DARK\",\"highContrast\":true}",
                "{\"fontScale\":120,\"highContrast\":true}",
                "{\"fontScale\":120,\"theme\":\"DARK\"}",
                "{}",
                "{\"fontScale\":79,\"theme\":\"DARK\",\"highContrast\":true}",
                "{\"fontScale\":151,\"theme\":\"DARK\",\"highContrast\":true}",
                "{\"fontScale\":120,\"theme\":\"SEPIA\",\"highContrast\":true}")) {
            Reply reply = putPreferences(user, body);
            assertThat(reply.status()).as(body).isEqualTo(400);
            assertThat((String) JsonPath.read(reply.body(), "$.code")).as(body).isEqualTo("VALIDATION_ERROR");
        }

        assertThat(rows(user)).isZero();
    }

    @Test
    void theDefaultsReturnedForAUserWithoutARowMatchTheColumnDefaultsOfTheV5Table() throws Exception {
        UUID user = seedUser();

        Reply defaults = getPreferences(user);

        // A row inserted with only the key takes the defaults declared by migration V5 ...
        UUID probe = seedUser();
        jdbc.update("INSERT INTO user_preferences (user_id) VALUES (?)", probe);
        Map<String, Object> stored = jdbc.queryForMap(
                "SELECT font_scale, theme, high_contrast, revision FROM user_preferences WHERE user_id = ?", probe);
        // ... and the API answers a user with no row with the same values (revision 0 marks "nothing stored yet").
        assertThat((int) JsonPath.read(defaults.body(), "$.fontScale")).isEqualTo(stored.get("font_scale"));
        assertThat((String) JsonPath.read(defaults.body(), "$.theme")).isEqualTo(stored.get("theme"));
        assertThat((boolean) JsonPath.read(defaults.body(), "$.highContrast")).isEqualTo(stored.get("high_contrast"));
        assertThat(defaults.revision()).isZero();
        assertThat(stored.get("revision")).isEqualTo(1);

        // Reset writes those same defaults.
        putPreferences(user, VALID);
        Reply reset = call(post("/api/v1/me/preferences/reset"), user);
        assertThat((int) JsonPath.read(reset.body(), "$.fontScale")).isEqualTo(stored.get("font_scale"));
        assertThat((String) JsonPath.read(reset.body(), "$.theme")).isEqualTo(stored.get("theme"));
        assertThat((boolean) JsonPath.read(reset.body(), "$.highContrast")).isEqualTo(stored.get("high_contrast"));
    }

    @Test
    void withoutATokenTheEndpointsAnswer401() throws Exception {
        var response = mvc.perform(get("/api/v1/me/preferences")).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(401);
    }
}
