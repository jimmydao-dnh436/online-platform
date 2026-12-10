package com.project.online_platform.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.jayway.jsonpath.JsonPath;
import com.project.online_platform.shared.contract.AccountAdministration;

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

    /** Each rate-limited call uses its own client address unless the test is explicitly testing the rate limiter. */
    private static final AtomicInteger NEXT_CLIENT = new AtomicInteger();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private AccountAdministration accountAdministration;

    @BeforeEach
    void emptyTheTables() {
        jdbc.execute("TRUNCATE password_reset_tokens, refresh_tokens, users CASCADE");
    }

    @Test
    void registerDoesNotLogTheUserIn() throws Exception {
        mvc.perform(post("/api/v1/auth/register").with(uniqueClient())
                        .contentType(MediaType.APPLICATION_JSON).content(REGISTER_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("NguyenVanA"))
                .andExpect(jsonPath("$.platformRole").value("USER"))
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.refreshToken").doesNotExist());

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

        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("learner@example.com"))
                .andExpect(jsonPath("$.platformRole").value("USER"));

        String refreshed = refresh(refresh).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String newRefresh = JsonPath.read(refreshed, "$.refreshToken");
        assertThat(newRefresh).isNotEqualTo(refresh);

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

        refresh(stolen).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));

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
    void aLockedAccountCannotLogInOrRefreshAndItsAccessTokenStopsWorkingEvenAfterUnlock() throws Exception {
        UUID userId = registerAndReturnId();
        String loginJson = login("NguyenVanA", PASSWORD).andReturn().getResponse().getContentAsString();
        String access = JsonPath.read(loginJson, "$.accessToken");
        String refresh = JsonPath.read(loginJson, "$.refreshToken");

        accountAdministration.changeStatus(userId, "LOCKED");

        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REVOKED"));
        login("NguyenVanA", PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
        refresh(refresh).andExpect(status().isUnauthorized());

        // Unlocking restores login, but never revives the pre-lock access or refresh tokens.
        accountAdministration.changeStatus(userId, "ACTIVE");
        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REVOKED"));
        refresh(refresh).andExpect(status().isUnauthorized());
        login("NguyenVanA", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void changingPasswordImmediatelyRevokesExistingAccessAndRefreshTokens() throws Exception {
        register();
        String loginJson = login("NguyenVanA", PASSWORD).andReturn().getResponse().getContentAsString();
        String oldAccess = JsonPath.read(loginJson, "$.accessToken");
        String oldRefresh = JsonPath.read(loginJson, "$.refreshToken");

        mvc.perform(put("/api/v1/auth/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + oldAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"S3curePass!\",\"newPassword\":\"BrandN3w!9\"}"))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + oldAccess))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REVOKED"));
        refresh(oldRefresh).andExpect(status().isUnauthorized());

        String newAccess = JsonPath.read(
                login("NguyenVanA", "BrandN3w!9").andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "$.accessToken");
        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + newAccess))
                .andExpect(status().isOk());
    }

    @Test
    void forgotPasswordInvalidatesOlderUnusedTokensAndResetRevokesExistingAccessTokens() throws Exception {
        UUID userId = registerAndReturnId();
        String loginJson = login("NguyenVanA", PASSWORD).andReturn().getResponse().getContentAsString();
        String oldAccess = JsonPath.read(loginJson, "$.accessToken");

        // Insert a known active reset token, then trigger /forgot-password: the earlier token must be invalidated.
        String firstRaw = "first-reset-token-12345678901234567890";
        jdbc.update("""
                INSERT INTO password_reset_tokens (id, user_id, token_hash, expires_at, created_at)
                VALUES (?, ?, ?, now() + interval '30 minutes', now())
                """, UUID.randomUUID(), userId, sha256Hex(firstRaw));

        mvc.perform(post("/api/v1/auth/forgot-password").with(uniqueClient())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"learner@example.com\"}"))
                .andExpect(status().isAccepted());

        assertThat(count("password_reset_tokens WHERE used_at IS NULL")).isEqualTo(1);
        mvc.perform(post("/api/v1/auth/reset-password").with(uniqueClient())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resetToken\":\"" + firstRaw + "\",\"newPassword\":\"ResetN3w!9\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_RESET_TOKEN"));

        // Seed a fresh known token and execute reset-password: old access token must stop working at once.
        String secondRaw = "second-reset-token-1234567890123456789";
        jdbc.update("""
                INSERT INTO password_reset_tokens (id, user_id, token_hash, expires_at, created_at)
                VALUES (?, ?, ?, now() + interval '30 minutes', now())
                """, UUID.randomUUID(), userId, sha256Hex(secondRaw));

        mvc.perform(post("/api/v1/auth/reset-password").with(uniqueClient())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resetToken\":\"" + secondRaw + "\",\"newPassword\":\"ResetN3w!9\"}"))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + oldAccess))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REVOKED"));
        login("NguyenVanA", "ResetN3w!9").andExpect(status().isOk());
    }

    @Test
    void aDeletedAccountsTokenIsRevokedOnMeAndCannotRefresh() throws Exception {
        register();
        String loginJson = login("NguyenVanA", PASSWORD).andReturn().getResponse().getContentAsString();
        String access = JsonPath.read(loginJson, "$.accessToken");
        String refresh = JsonPath.read(loginJson, "$.refreshToken");

        jdbc.update("UPDATE users SET deleted_at = now() WHERE username = 'NguyenVanA'");

        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REVOKED"));
        refresh(refresh).andExpect(status().isUnauthorized());
    }

    @Test
    void duplicateEmailOrUsernameIsRefusedWith409() throws Exception {
        register();

        mvc.perform(post("/api/v1/auth/register").with(uniqueClient())
                        .contentType(MediaType.APPLICATION_JSON).content(REGISTER_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"));
        String sameUsernameOtherEmail = REGISTER_BODY.replace("learner@example.com", "other@example.com")
                .replace("NguyenVanA", "nguyenvana");
        mvc.perform(post("/api/v1/auth/register").with(uniqueClient())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sameUsernameOtherEmail))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("USERNAME_ALREADY_EXISTS"));
    }

    @Test
    void twoSimultaneousRegistrationsOfTheSameEmailGiveOneCreatedAndOneConflict() throws Exception {
        int contenders = 2;
        ExecutorService pool = Executors.newFixedThreadPool(contenders);
        CountDownLatch ready = new CountDownLatch(contenders);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < contenders; i++) {
            String body = REGISTER_BODY.replace("NguyenVanA", "NguyenVan" + i);
            results.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return mvc.perform(post("/api/v1/auth/register").with(uniqueClient())
                        .contentType(MediaType.APPLICATION_JSON)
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
    void theSixthAttemptFromOneAddressIsRefusedWith429OnLoginAndForgotPassword() throws Exception {
        register();
        String sameClient = nextAddress();

        for (int attempt = 1; attempt <= 5; attempt++) {
            loginFrom(sameClient, "NguyenVanA", "Wrong1!pass").andExpect(status().isUnauthorized());
        }
        loginFrom(sameClient, "NguyenVanA", PASSWORD).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"));

        String forgotClient = nextAddress();
        for (int attempt = 1; attempt <= 5; attempt++) {
            mvc.perform(post("/api/v1/auth/forgot-password").with(client(forgotClient))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"nobody@example.com\"}"))
                    .andExpect(status().isAccepted());
        }
        mvc.perform(post("/api/v1/auth/forgot-password").with(client(forgotClient))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.com\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"));
    }

    private int count(String tableAndCondition) {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM " + tableAndCondition, Integer.class);
        return count == null ? 0 : count;
    }

    private void register() throws Exception {
        mvc.perform(post("/api/v1/auth/register").with(uniqueClient())
                        .contentType(MediaType.APPLICATION_JSON).content(REGISTER_BODY))
                .andExpect(status().isCreated());
    }

    private UUID registerAndReturnId() throws Exception {
        String json = mvc.perform(post("/api/v1/auth/register").with(uniqueClient())
                        .contentType(MediaType.APPLICATION_JSON).content(REGISTER_BODY))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private static String nextAddress() {
        int n = NEXT_CLIENT.incrementAndGet();
        return "10.1." + ((n / 250) % 250) + "." + (n % 250 + 1);
    }

    private static RequestPostProcessor uniqueClient() {
        return client(nextAddress());
    }

    private static RequestPostProcessor client(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    private ResultActions login(String identifier, String password) throws Exception {
        return loginFrom(nextAddress(), identifier, password);
    }

    private ResultActions loginFrom(String clientAddress, String identifier, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"" + identifier + "\",\"password\":\"" + password + "\"}")
                .with(client(clientAddress)));
    }

    private ResultActions refresh(String token) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"" + token + "\"}"));
    }

    private ResultActions logout(String token) throws Exception {
        return mvc.perform(post("/api/v1/auth/logout")
                .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"" + token + "\"}"));
    }

    private static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
