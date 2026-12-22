package com.project.online_platform.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.project.online_platform.shared.security.jwt.JwtUtils;
import com.project.online_platform.support.PostgresIntegrationTest;

/**
 * Real PostgreSQL and the real security chain for the two user endpoints of the Administration module:
 * <ul>
 *   <li>{@code PATCH /api/v1/admin/users/{id}/status}: after a lock, the access token the user already holds is
 *       rejected ({@code auth_version} moved), refresh tokens are revoked, and the change is audited;</li>
 *   <li>{@code GET /api/v1/admin/users}: no filter, an empty {@code q}, a status-only filter, and a {@code q} made of
 *       {@code %} or {@code _} (matched literally, never as a LIKE wildcard).</li>
 * </ul>
 * Every row uses a random token in its names, and the assertions only look for the rows this test created, so other
 * test classes sharing the database cannot change the outcome.
 */
@AutoConfigureMockMvc
class AdminUserEndpointsPostgresTest extends PostgresIntegrationTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    @Autowired
    private MockMvc mvc;
    @Autowired
    private JwtUtils jwtUtils;

    private final List<UUID> users = new ArrayList<>();

    /**
     * Waits for the asynchronous listener that notifies a locked user, then removes everything that references the
     * seeded users (refresh tokens, audit rows, event publications; notifications go with the user).
     */
    @AfterEach
    void removeSeededRows() {
        for (UUID user : users) {
            await().atMost(TIMEOUT).until(() -> jdbc.queryForObject("SELECT count(*) FROM event_publication "
                    + "WHERE completion_date IS NULL AND serialized_event LIKE ?", Integer.class,
                    "%" + user + "%") == 0);
            jdbc.update("DELETE FROM event_publication WHERE serialized_event LIKE ?", "%" + user + "%");
            jdbc.update("DELETE FROM audit_entry_details WHERE audit_entry_id IN "
                    + "(SELECT id FROM audit_entries WHERE actor_id = ? OR target_id = ?)", user, user);
            jdbc.update("DELETE FROM audit_entries WHERE actor_id = ? OR target_id = ?", user, user);
            jdbc.update("DELETE FROM refresh_tokens WHERE user_id = ?", user);
            jdbc.update("DELETE FROM users WHERE id = ?", user);
        }
        users.clear();
    }

    private static String token() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private UUID insertUser(String username, String displayName, String role, String status) {
        return insertUserWithEmail(username, username + "@example.test", displayName, role, status);
    }

    /** Same as {@link #insertUser} with an explicit e-mail, for tests that need an unusual (for example very long) one. */
    private UUID insertUserWithEmail(String username, String email, String displayName, String role, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, username, email, display_name, password_hash, platform_role, status) "
                + "VALUES (?, ?, ?, ?, 'not-a-real-hash', ?, ?)", id, username, email, displayName, role, status);
        users.add(id);
        return id;
    }

    private String bearer(UUID id, String role) {
        return "Bearer " + jwtUtils.generateAccessToken(id, "someone@example.test", List.of(role), 0);
    }

    /**
     * Ids of the users in the first page of {@code GET /admin/users}, read from the JSON body. The query is given as
     * name/value pairs and set with {@code param(...)}, which sends the raw text: writing {@code q=%25x} into the URL
     * template would be encoded a second time by MockMvc and arrive as the three characters {@code %25}.
     */
    private List<String> listedIds(UUID admin, String... nameValuePairs) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/v1/admin/users")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin, "ADMIN")).param("size", "50");
        for (int i = 0; i < nameValuePairs.length; i += 2) {
            request.param(nameValuePairs[i], nameValuePairs[i + 1]);
        }
        String body = mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.content[*].id");
    }

    // ------------------------------------------------------------------ PATCH /admin/users/{id}/status

    @Test
    void afterTheAccountIsLockedTheTokenItAlreadyHoldsIsRejectedAndItsRefreshTokensAreRevoked() throws Exception {
        String t = token();
        UUID admin = insertUser("adm" + t, "Admin " + t, "ADMIN", "ACTIVE");
        UUID target = insertUser("usr" + t, "User " + t, "USER", "ACTIVE");
        jdbc.update("INSERT INTO refresh_tokens (user_id, token_hash, expires_at) "
                + "VALUES (?, ?, now() + interval '7 days')", target, "b".repeat(64));
        String oldToken = bearer(target, "USER");
        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, oldToken))
                .andExpect(status().isOk());

        mvc.perform(patch("/api/v1/admin/users/{id}/status", target)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"LOCKED\",\"reason\":\"abuse\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LOCKED"));

        // The same token, still inside its 15 minutes, no longer works: the session version moved on.
        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, oldToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REVOKED"));
        assertThat(jdbc.queryForObject("SELECT auth_version FROM users WHERE id = ?", Integer.class, target))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_tokens WHERE user_id = ? AND revoked_at IS NULL",
                Integer.class, target)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_entries WHERE target_id = ? "
                + "AND action = 'ACCOUNT_LOCKED'", Integer.class, target)).isEqualTo(1);

        // Unlocking does not bring the old token back either: the user has to log in again.
        mvc.perform(patch("/api/v1/admin/users/{id}/status", target)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, oldToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REVOKED"));
    }

    @Test
    void aPlainUserCannotLockAnAccountOrListUsers() throws Exception {
        String t = token();
        UUID plain = insertUser("pln" + t, "Plain " + t, "USER", "ACTIVE");
        UUID target = insertUser("tgt" + t, "Target " + t, "USER", "ACTIVE");

        mvc.perform(patch("/api/v1/admin/users/{id}/status", target)
                        .header(HttpHeaders.AUTHORIZATION, bearer(plain, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"LOCKED\"}"))
                .andExpect(status().isForbidden())
                // Refused by the URL rule of the whole /admin area before the controller runs, so the code is the
                // security chain's ACCESS_DENIED (the in-controller ADMIN_ONLY check stays as a second layer).
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        mvc.perform(get("/api/v1/admin/users").header(HttpHeaders.AUTHORIZATION, bearer(plain, "USER")))
                .andExpect(status().isForbidden());

        assertThat(jdbc.queryForObject("SELECT status FROM users WHERE id = ?", String.class, target))
                .isEqualTo("ACTIVE");
    }

    // ------------------------------------------------------------------ GET /admin/users

    @Test
    void withoutAFilterTheNewestUsersAreListed() throws Exception {
        String t = token();
        UUID admin = insertUser("adm" + t, "Admin " + t, "ADMIN", "ACTIVE");
        UUID one = insertUser("one" + t, "One " + t, "USER", "ACTIVE");
        UUID two = insertUser("two" + t, "Two " + t, "USER", "LOCKED");

        assertThat(listedIds(admin)).contains(admin.toString(), one.toString(), two.toString());
    }

    @Test
    void anEmptyOrBlankQueryMeansNoFilter() throws Exception {
        String t = token();
        UUID admin = insertUser("adm" + t, "Admin " + t, "ADMIN", "ACTIVE");
        UUID one = insertUser("one" + t, "One " + t, "USER", "ACTIVE");
        UUID two = insertUser("two" + t, "Two " + t, "USER", "LOCKED");

        // An empty or blank q must not become the pattern "%%" or an empty string matched against nothing.
        assertThat(listedIds(admin, "q", "")).contains(admin.toString(), one.toString(), two.toString());
        assertThat(listedIds(admin, "q", "  ")).contains(admin.toString(), one.toString(), two.toString());
    }

    @Test
    void aStatusOnlyFilterKeepsOnlyThatStatus() throws Exception {
        String t = token();
        UUID admin = insertUser("adm" + t, "Admin " + t, "ADMIN", "ACTIVE");
        UUID active = insertUser("act" + t, "Active " + t, "USER", "ACTIVE");
        // Created last, so it is on the first page whatever else is stored.
        UUID locked = insertUser("lck" + t, "Locked " + t, "USER", "LOCKED");

        String body = mvc.perform(get("/api/v1/admin/users").param("status", "LOCKED").param("size", "50")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin, "ADMIN")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        List<String> ids = JsonPath.read(body, "$.content[*].id");
        List<String> statuses = JsonPath.read(body, "$.content[*].status");
        assertThat(ids).contains(locked.toString()).doesNotContain(active.toString(), admin.toString());
        assertThat(statuses).isNotEmpty().containsOnly("LOCKED");
    }

    @Test
    void percentAndUnderscoreInTheQueryMatchThemselvesAndNotAsWildcards() throws Exception {
        String t = token();
        UUID admin = insertUser("adm" + t, "Admin " + t, "ADMIN", "ACTIVE");
        UUID underscore = insertUser("a_" + t, "Underscore " + t, "USER", "ACTIVE");
        UUID otherChar = insertUser("ax" + t, "Other " + t, "USER", "ACTIVE");
        UUID percent = insertUser("pc" + t, "100%" + t, "USER", "ACTIVE");
        UUID noPercent = insertUser("np" + t, "100" + t, "USER", "ACTIVE");

        // As a wildcard "_" would also match "ax<t>", and "%<t>" would also match "100<t>".
        List<String> byUnderscore = listedIds(admin, "q", "a_" + t);
        assertThat(byUnderscore).containsExactly(underscore.toString());
        assertThat(byUnderscore).doesNotContain(otherChar.toString());

        List<String> byPercent = listedIds(admin, "q", "%" + t);
        assertThat(byPercent).containsExactly(percent.toString());
        assertThat(byPercent).doesNotContain(noPercent.toString());

        // A lone "%" matches only names that really contain a percent sign, never "everyone".
        List<String> lonePercent = listedIds(admin, "q", "%");
        assertThat(lonePercent).contains(percent.toString()).doesNotContain(noPercent.toString(), admin.toString());
    }

    // ------------------------------------------------------------------ GET /admin/users with long or accented q

    @Test
    void aVeryLongQueryDoesNotMatchARowThatOnlyEndsLikeItsTruncatedForm() throws Exception {
        String t = token();
        UUID admin = insertUser("adm" + t, "Admin " + t, "ADMIN", "ACTIVE");
        // The widest value the column holds (255 characters). If the pattern were cut to varchar(255) by the
        // cast, "%" + 254 letters would match this row although it does not contain the 300 letters asked for.
        UUID widestEmail = insertUserWithEmail("wid" + t, "a".repeat(255), "Wide " + t, "USER", "ACTIVE");

        assertThat(listedIds(admin, "q", "a".repeat(300))).doesNotContain(widestEmail.toString());
        // The same row is found when the text really is contained in it.
        assertThat(listedIds(admin, "q", "a".repeat(250))).contains(widestEmail.toString());
    }

    @Test
    void aVeryLongQueryMadeOfEscapedCharactersIsAnsweredAndNeverCutInsideAnEscapePair() throws Exception {
        String t = token();
        UUID admin = insertUser("adm" + t, "Admin " + t, "ADMIN", "ACTIVE");
        UUID percent = insertUser("pc" + t, "100%" + t, "USER", "ACTIVE");

        // 300 characters that each need an escape: the LIKE pattern is about 600 characters long. A cut in the
        // middle of an "!%" pair would end the pattern with a lone escape character, which PostgreSQL rejects.
        mvc.perform(get("/api/v1/admin/users").param("q", "%".repeat(300)).param("size", "50")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin, "ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/users").param("q", "!%".repeat(150)).param("size", "50")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin, "ADMIN")))
                .andExpect(status().isOk());
        // Short escaped text still works next to the long one.
        assertThat(listedIds(admin, "q", "%" + t)).containsExactly(percent.toString());
    }

    @Test
    void anAccentedQueryMatchesIgnoringCaseAndDoesNotMatchTheUnaccentedLetter() throws Exception {
        String t = token();
        UUID admin = insertUser("adm" + t, "Admin " + t, "ADMIN", "ACTIVE");
        UUID accented = insertUser("vn" + t, "Nguyễn " + t, "USER", "ACTIVE");
        UUID plain = insertUser("pl" + t, "Nguyen " + t, "USER", "ACTIVE");

        // Lower and upper case of the accented letters are folded by lower() on both sides of the comparison.
        assertThat(listedIds(admin, "q", "nguyễn " + t)).containsExactly(accented.toString());
        assertThat(listedIds(admin, "q", "NGUYỄN " + t)).containsExactly(accented.toString());
        // No accent folding: "Nguyen" is a different name from "Nguyễn".
        assertThat(listedIds(admin, "q", "Nguyen " + t)).containsExactly(plain.toString());
    }
}
