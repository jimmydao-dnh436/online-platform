package com.project.online_platform.pkg.security;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.project.online_platform.pkg.jwtutils.ClockConfig;
import com.project.online_platform.pkg.jwtutils.JwtConfig;
import com.project.online_platform.pkg.jwtutils.JwtProperties;
import com.project.online_platform.pkg.jwtutils.JwtUtils;
import com.project.online_platform.user.controller.AuthController;
import com.project.online_platform.user.dto.ProfileResponse;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.PlatformRole;
import com.project.online_platform.user.service.LoginService;
import com.project.online_platform.user.service.LogoutService;
import com.project.online_platform.user.service.ProfileService;
import com.project.online_platform.user.service.RefreshService;
import com.project.online_platform.user.service.RegisterService;

/**
 * The real security filter chain with real JWT verification, in front of the auth controller. Only the use
 * cases are mocked, so no database is needed. This is what proves FR-ACC-10: protected paths refuse requests
 * without a valid token, and the public ones do not.
 */
@WebMvcTest(AuthController.class)
@Import({ SecurityConfig.class, JwtConfig.class, ClockConfig.class, JwtUtils.class,
        SecurityConfigTest.AdminOnlyController.class })
@TestPropertySource(properties = {
        // 32 bytes of Base64: the minimum JwtConfig accepts. A fixed test key, never used outside tests.
        "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.jwt.issuer=online-platform",
        "app.jwt.access-token-ttl=15m",
        "app.jwt.refresh-token-ttl=7d" })
class SecurityConfigTest {

    /**
     * The web slice does not load the user module's UserDetailsService. Without one, Spring Security's global
     * AuthenticationManager (which SecurityConfig exposes as a bean) has nothing to delegate to and a rejected
     * token would loop forever. The real application always has this bean; here it knows nobody.
     */
    @TestConfiguration
    static class NoUsersConfig {

        @Bean
        UserDetailsService noUsers() {
            return username -> {
                throw new UsernameNotFoundException("no users in this test");
            };
        }

        @Bean
        PasswordEncoder passwordEncoder() {
            return new BCryptPasswordEncoder(4);
        }
    }

    /** A stand-in for a future administration endpoint, to prove the role check works end to end. */
    @RestController
    static class AdminOnlyController {

        @GetMapping("/api/v1/admin/ping")
        @PreAuthorize("hasRole('ADMIN')")
        String ping() {
            return "pong";
        }
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    private JwtEncoder jwtEncoder;
    @Autowired
    private JwtProperties props;

    @MockitoBean
    private RegisterService registerService;
    @MockitoBean
    private LoginService loginService;
    @MockitoBean
    private RefreshService refreshService;
    @MockitoBean
    private LogoutService logoutService;
    @MockitoBean
    private ProfileService profileService;

    @Test
    void aProtectedEndpointWithoutATokenIsRefused() throws Exception {
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void anEndpointNobodyListedIsProtectedByDefault() throws Exception {
        // Not mapped to any controller: the security rule answers before routing, so it is 401, not 404.
        mvc.perform(get("/api/v1/something-else")).andExpect(status().isUnauthorized());
    }

    @Test
    void aGarbageTokenIsRefused() throws Exception {
        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aTokenSignedWithAnotherKeyIsRefused() throws Exception {
        byte[] otherKeyBytes = Base64.getDecoder().decode("ZmVkY2JhOTg3NjU0MzIxMGZlZGNiYTk4NzY1NDMyMTA=");
        SecretKey otherKey = new SecretKeySpec(otherKeyBytes, "HmacSHA256");
        JwtEncoder foreignEncoder = new org.springframework.security.oauth2.jwt.NimbusJwtEncoder(new ImmutableSecret<>(otherKey));
        String forged = new JwtUtils(foreignEncoder, props, Clock.systemUTC())
                .generateAccessToken(UUID.randomUUID(), "attacker@example.com", List.of("USER"));

        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + forged))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anExpiredTokenIsRefused() throws Exception {
        // Issued with the right key, but a clock one day in the past, so the 15-minute lifetime is over.
        Clock yesterday = Clock.fixed(Instant.now().minusSeconds(86_400), ZoneOffset.UTC);
        String expired = new JwtUtils(jwtEncoder, props, yesterday)
                .generateAccessToken(UUID.randomUUID(), "learner@example.com", List.of("USER"));

        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + expired))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aValidTokenReachesTheControllerWithItsSubject() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = jwtUtils.generateAccessToken(userId, "learner@example.com", List.of("USER"));
        when(profileService.getProfile(userId)).thenReturn(new ProfileResponse(userId, "NguyenVanA",
                "learner@example.com", "Nguyen Van A", PlatformRole.USER, AccountStatus.ACTIVE,
                Instant.parse("2026-09-30T08:15:00Z")));

        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId.toString()));
        verify(profileService).getProfile(userId);
    }

    @Test
    void aTokenWithTheAdminRoleReachesAnAdminEndpoint() throws Exception {
        String token = jwtUtils.generateAccessToken(UUID.randomUUID(), "admin@example.com", List.of("ADMIN"));

        mvc.perform(get("/api/v1/admin/ping").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void aTokenWithTheUserRoleIsForbiddenOnAnAdminEndpoint() throws Exception {
        String token = jwtUtils.generateAccessToken(UUID.randomUUID(), "learner@example.com", List.of("USER"));

        mvc.perform(get("/api/v1/admin/ping").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void anAdminEndpointWithoutATokenIsUnauthorized() throws Exception {
        mvc.perform(get("/api/v1/admin/ping")).andExpect(status().isUnauthorized());
    }

    @Test
    void thePublicAuthEndpointsNeedNoToken() throws Exception {
        // An empty body is rejected by validation (400). Reaching validation proves security let the request in.
        for (String path : new String[] { "register", "login", "refresh", "logout" }) {
            mvc.perform(post("/api/v1/auth/" + path).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void theApiDocumentationIsPublic() throws Exception {
        // No springdoc beans exist in this slice, so the path is simply unmapped: 404 means "not blocked by security".
        mvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isNotFound());
    }
}
