package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

/**
 * The seeded administrator against a real database: it is created once, can log in, and its token carries the
 * {@code ADMIN} role. The credentials below exist only for this test class.
 */
@SpringBootTest(properties = {
        "app.admin.email=admin@example.com",
        "app.admin.username=admin",
        "app.admin.password=Adm1n!Passw0rd" })
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class AdminSeedIntegrationTest {

    @Autowired
    private AdminSeeder seeder;
    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private JwtDecoder jwtDecoder;

    @BeforeEach
    void startFromAnEmptyDatabaseAndSeed() {
        jdbc.execute("TRUNCATE refresh_tokens, users CASCADE");
        seeder.run(null);
    }

    @Test
    void seedingTwiceStillLeavesOneAdministrator() {
        seeder.run(null);

        Integer admins = jdbc.queryForObject(
                "SELECT count(*) FROM users WHERE platform_role = 'ADMIN'", Integer.class);
        assertThat(admins).isEqualTo(1);
    }

    @Test
    void theSeededAdministratorLogsInWithTheAdminRoleInTheToken() throws Exception {
        String loginJson = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"admin\",\"password\":\"Adm1n!Passw0rd\"}")
                        .with(request -> {
                            request.setRemoteAddr("10.2.0.1");
                            return request;
                        }))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String access = JsonPath.read(loginJson, "$.accessToken");

        List<String> roles = jwtDecoder.decode(access).getClaim("roles");
        assertThat(roles).containsExactly("ADMIN");
        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.platformRole").value("ADMIN"));
    }

    @Test
    void theStoredPasswordIsAHashNotTheRawPassword() {
        String stored = jdbc.queryForObject("SELECT password_hash FROM users WHERE username = 'admin'",
                String.class);

        assertThat(stored).startsWith("$2").doesNotContain("Adm1n!Passw0rd");
    }
}
