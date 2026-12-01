package com.project.online_platform.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

/**
 * End-to-end check of the account life cycle against a real PostgreSQL: Flyway builds the schema, the real
 * services and repositories run, and requests go through the real security filter chain.
 * It is skipped when no database is configured, so {@code ./mvnw test} stays green on a machine without one;
 * CI sets DB_URL and therefore always runs it.
 * <p>
 * No {@code @Transactional} on the class: several cases only work if the data is really committed (the
 * revocation after a reused token, the race between two registrations), and a test-wide transaction that rolls
 * back would hide exactly that.
 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class AuthFlowIntegrationTest {

    private static final String REGISTER_BODY = """
            {"username":"NguyenVanA","email":"learner@example.com","password":"S3curePass!","displayName":"Nguyen Van A"}
            """;
    private static final String PASSWORD = "S3curePass!";

    /** Each login comes from its own client address, so the 5-per-minute limit never couples two tests. */
    private static final AtomicInteger NEXT_CLIENT = new AtomicInteger();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void emptyTheTables() {
        // Each test starts from an empty database; refresh_tokens first because it references users.
        jdbc.execute("TRUNCATE refresh_tokens, users CASCADE");
    }

    @Test
    void registerDoesNotLogTheUserIn() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(REGISTER_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("NguyenVanA"))
                .andExpect(jsonPath("$.platformRole").value("USER"))
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.refreshToken").doesNotExist());

        // Nothing but the account row exists: no refresh token was issued.
        assertThat(count("users")).isEqualTo(1);
        assertThat(count("refresh_tokens")).isZero();
    }

    @Test
    void registerThenLoginThenMeThenRefreshThenLogout() throws Exception {
        register();
        String loginJson = login("NguyenVanA", PASSWORD).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String access = JsonPath.read(loginJson, "$.accessToken");
        String refresh = JsonPath.read(loginJson, "$.refreshToken");

        // /me reads the account from the database using the id in the token.
        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("learner@example.com"))
                .andExpect(jsonPath("$.platformRole").value("USER"));

        // Rotation: the old refresh token is replaced by a new one.
        String refreshed = refresh(refresh).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String newRefresh = JsonPath.read(refreshed, "$.refreshToken");
        assertThat(newRefresh).isNotEqualTo(refresh);

        // Logout revokes the new token; logging out twice is still 204 (idempotent).
        logout(newRefresh).andExpect(status().isNoContent());
        logout(newRefresh).andExpect(status().isNoContent());
        refresh(newRefresh).andExpect(status().isUnauthorized());
    }

    @Test
    void reusingARotatedTokenRevokesTheWholeFamilyAndTheRevocationIsCommitted() throws Exception {
        register();
        String stolen = JsonPath.read(login("NguyenVanA", PASSWORD).andReturn().getResponse().getContentAsString(),
                "$.refreshToken");

        String rotated = refresh(stolen).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String legitimate = JsonPath.read(rotated, "$.refreshToken");

        // The attacker replays the old token: 401, and every token of the user is revoked.
        refresh(stolen).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));

        // Proof that noRollbackFor works: the revocation survived the exception, so the token that was
        // still valid a moment ago is now dead as well.
        refresh(legitimate).andExpect(status().isUnauthorized());
        assertThat(count("refresh_tokens WHERE revoked_at IS NULL")).isZero();
    }

    @Test
    void wrongPasswordAndUnknownAccountGetTheSameAnswer() throws Exception {
        register();

        login("NguyenVanA", "Wrong1!pass").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        login("nobody", PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void aLockedAccountCannotLogInOrRefresh() throws Exception {
        register();
        String loginJson = login("NguyenVanA", PASSWORD).andReturn().getResponse().getContentAsString();
        String refresh = JsonPath.read(loginJson, "$.refreshToken");

        jdbc.update("UPDATE users SET status = 'LOCKED' WHERE username = 'NguyenVanA'");

        login("NguyenVanA", PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
        // The refresh is refused too, and the token is not consumed: after an unlock it works again.
        refresh(refresh).andExpect(status().isForbidden());
        jdbc.update("UPDATE users SET status = 'ACTIVE' WHERE username = 'NguyenVanA'");
        refresh(refresh).andExpect(status().isOk());
    }

    @Test
    void aDeletedAccountGets404OnMeAndCannotRefresh() throws Exception {
        register();
        String loginJson = login("NguyenVanA", PASSWORD).andReturn().getResponse().getContentAsString();
        String access = JsonPath.read(loginJson, "$.accessToken");
        String refresh = JsonPath.read(loginJson, "$.refreshToken");

        jdbc.update("UPDATE users SET deleted_at = now() WHERE username = 'NguyenVanA'");

        // The token is still valid for a while, but the account is gone.
        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        refresh(refresh).andExpect(status().isUnauthorized());
    }

    @Test
    void duplicateEmailOrUsernameIsRefusedWith409() throws Exception {
        register();

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(REGISTER_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"));
        String sameUsernameOtherEmail = REGISTER_BODY.replace("learner@example.com", "other@example.com")
                .replace("NguyenVanA", "nguyenvana");
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(sameUsernameOtherEmail))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("USERNAME_ALREADY_EXISTS"));
    }

    /**
     * Two registrations with the same email at the same moment. Both can pass the "does it exist" check; the
     * unique index in PostgreSQL decides, and the loser must get 409, not 500.
     */
    @Test
    void twoSimultaneousRegistrationsOfTheSameEmailGiveOneCreatedAndOneConflict() throws Exception {
        int contenders = 2;
        ExecutorService pool = Executors.newFixedThreadPool(contenders);
        CountDownLatch ready = new CountDownLatch(contenders);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < contenders; i++) {
            // Different usernames, same email: only uq_users_email can reject the second one.
            String body = REGISTER_BODY.replace("NguyenVanA", "NguyenVan" + i);
            results.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body)).andReturn().getResponse().getStatus();
            }));
        }
        ready.await();
        go.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> result : results) {
            statuses.add(result.get());
        }
        pool.shutdown();

        Collections.sort(statuses);
        assertThat(statuses).containsExactly(201, 409);
        assertThat(count("users")).isEqualTo(1);
    }

    @Test
    void theSixthLoginAttemptFromOneAddressIsRefusedWith429() throws Exception {
        register();
        String sameClient = "10.9.9." + NEXT_CLIENT.incrementAndGet();

        for (int attempt = 1; attempt <= 5; attempt++) {
            loginFrom(sameClient, "NguyenVanA", "Wrong1!pass").andExpect(status().isUnauthorized());
        }

        loginFrom(sameClient, "NguyenVanA", PASSWORD).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"));
    }

    private int count(String tableAndCondition) {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM " + tableAndCondition, Integer.class);
        return count == null ? 0 : count;
    }

    private void register() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(REGISTER_BODY))
                .andExpect(status().isCreated());
    }

    private ResultActions login(String identifier, String password) throws Exception {
        return loginFrom("10.1.0." + NEXT_CLIENT.incrementAndGet(), identifier, password);
    }

    private ResultActions loginFrom(String clientAddress, String identifier, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"" + identifier + "\",\"password\":\"" + password + "\"}")
                .with(request -> {
                    request.setRemoteAddr(clientAddress);
                    return request;
                }));
    }

    private ResultActions refresh(String token) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"" + token + "\"}"));
    }

    private ResultActions logout(String token) throws Exception {
        return mvc.perform(post("/api/v1/auth/logout")
                .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"" + token + "\"}"));
    }
}
