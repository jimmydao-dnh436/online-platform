package com.project.online_platform.shared.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.project.online_platform.shared.config.ClockConfig;
import com.project.online_platform.shared.security.jwt.JwtConfig;
import com.project.online_platform.shared.security.jwt.JwtProperties;
import com.project.online_platform.shared.security.jwt.JwtUtils;
import com.project.online_platform.shared.security.rbac.JwtPermissionAuthoritiesConverter;
import com.project.online_platform.shared.security.rbac.RbacTestPolicies;
import com.project.online_platform.user.controller.AuthController;
import com.project.online_platform.user.dto.ProfileResponse;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.PlatformRole;
import com.project.online_platform.user.service.*;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;

/**
 * The real security filter chain with real JWT verification, in front of the auth controller. Only the use
 * cases are mocked, so no database is needed. This is what proves FR-ACC-10: protected paths refuse requests
 * without a valid token, and the public ones do not.
 */
@WebMvcTest(AuthController.class)
@Import({ SecurityConfig.class, JwtConfig.class, ClockConfig.class, JwtUtils.class,
        SecurityConfigTest.AdminOnlyController.class, SecurityConfigTest.CatalogStandIn.class })
@TestPropertySource(properties = {
        // 32 bytes of Base64: the minimum JwtConfig accepts. A fixed test key, never used outside tests.
        "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.jwt.issuer=online-platform",
        "app.jwt.access-token-ttl=15m",
        "app.jwt.refresh-token-ttl=7d",
        "app.cors.allowed-origins=http://localhost:5173,https://app.learnanywhere.test" })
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

        @Bean
        JwtPermissionAuthoritiesConverter jwtPermissionAuthoritiesConverter() {
            return new JwtPermissionAuthoritiesConverter(RbacTestPolicies.seededPolicy());
        }
    }

    /** A stand-in for administration and RBAC permission endpoints, to prove role + permission checks end to end. */
    @RestController
    static class AdminOnlyController {

        @GetMapping("/api/v1/admin/ping")
        @PreAuthorize("hasRole('ADMIN')")
        String ping() {
            return "pong";
        }

        @GetMapping("/api/v1/admin/category-guard")
        @PreAuthorize("hasAuthority('category:manage')")
        String categoryGuard() {
            return "allowed";
        }

        @GetMapping("/api/v1/instructor/course-create-guard")
        @PreAuthorize("hasAuthority('course:create')")
        String courseCreateGuard() {
            return "allowed";
        }
    }

    /**
     * Stand-in for the Course module's catalog routes (the web slice loads no Course controller), plus one
     * deeper route that must stay protected. Only the URL pattern matters to the security rules under test.
     */
    @RestController
    static class CatalogStandIn {

        @GetMapping("/api/v1/courses")
        String list() {
            return "list";
        }

        @GetMapping("/api/v1/courses/{slug}")
        String bySlug(@PathVariable String slug) {
            return slug;
        }

        @GetMapping("/api/v1/categories")
        String categories() {
            return "categories";
        }

        @GetMapping("/api/v1/courses/{id}/sections")
        String sections(@PathVariable String id) {
            return "sections";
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
    @MockitoBean
    private ChangePasswordService changePasswordService;
    @MockitoBean
    private PasswordResetService passwordResetService;
    /**
     * The user module's implementation is not part of the web slice. By default every account is active with
     * session version 0, which is the version the helper below puts into the tokens, so the tests that are not
     * about revocation behave as before.
     */
    @MockitoBean
    private AccountSessionLookup sessions;

    @BeforeEach
    void everyAccountIsActiveAtVersionZero() {
        when(sessions.find(any(UUID.class))).thenReturn(Optional.of(new AccountSession(false, 0)));
    }

    /** A real signed token that carries the given {@code ver} claim, or none at all when {@code ver} is null. */
    private String tokenWithVersion(UUID userId, Integer ver) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder().issuer(props.issuer()).subject(userId.toString())
                .id(UUID.randomUUID().toString()).issuedAt(now).expiresAt(now.plus(props.accessTokenTtl()))
                .claim("email", "learner@example.com").claim(JwtUtils.ROLES_CLAIM, List.of("USER"));
        if (ver != null) {
            claims.claim(JwtUtils.VERSION_CLAIM, ver);
        }
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build()))
                .getTokenValue();
    }

    private static final String PROBLEM = "application/problem+json";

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
                .generateAccessToken(UUID.randomUUID(), "attacker@example.com", List.of("USER"), 0);

        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + forged))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anExpiredTokenIsRefused() throws Exception {
        // Issued with the right key, but a clock one day in the past, so the 15-minute lifetime is over.
        Clock yesterday = Clock.fixed(Instant.now().minusSeconds(86_400), ZoneOffset.UTC);
        String expired = new JwtUtils(jwtEncoder, props, yesterday)
                .generateAccessToken(UUID.randomUUID(), "learner@example.com", List.of("USER"), 0);

        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + expired))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aValidTokenReachesTheControllerWithItsSubject() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = jwtUtils.generateAccessToken(userId, "learner@example.com", List.of("USER"), 0);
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
        String token = jwtUtils.generateAccessToken(UUID.randomUUID(), "admin@example.com", List.of("ADMIN"), 0);

        mvc.perform(get("/api/v1/admin/ping").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void aTokenWithTheUserRoleIsForbiddenOnAnAdminEndpoint() throws Exception {
        String token = jwtUtils.generateAccessToken(UUID.randomUUID(), "learner@example.com", List.of("USER"), 0);

        mvc.perform(get("/api/v1/admin/ping").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void theAdminUrlSpaceIsClosedToNonAdminsEvenWhereAnEndpointHasNoAnnotation() throws Exception {
        // No controller is mapped here, so only the URL-level rule can answer. It is the safety net for a future
        // admin endpoint that forgets @PreAuthorize: the request never reaches the handler.
        String userToken = jwtUtils.generateAccessToken(UUID.randomUUID(), "learner@example.com", List.of("USER"), 0);
        String adminToken = jwtUtils.generateAccessToken(UUID.randomUUID(), "admin@example.com", List.of("ADMIN"), 0);

        mvc.perform(get("/api/v1/admin/not-mapped-anywhere").header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM))
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        // An administrator passes the rule and then meets the missing handler, not a refusal.
        mvc.perform(get("/api/v1/admin/not-mapped-anywhere").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/admin/not-mapped-anywhere")).andExpect(status().isUnauthorized());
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
    void theThreePublicCatalogRoutesAnswerAGuestWith200() throws Exception {
        mvc.perform(get("/api/v1/courses")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/courses/java-basics")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/categories")).andExpect(status().isOk());
    }

    @Test
    void aValidTokenOnAPublicCatalogRouteIsAccepted() throws Exception {
        String token = jwtUtils.generateAccessToken(UUID.randomUUID(), "learner@example.com", List.of("USER"), 0);

        mvc.perform(get("/api/v1/courses").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void aBadTokenOnAPublicCatalogRouteIsStill401() throws Exception {
        for (String path : new String[] { "/api/v1/courses", "/api/v1/courses/java-basics", "/api/v1/categories" }) {
            mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void anExpiredTokenOnAPublicCatalogRouteIsStill401() throws Exception {
        Clock yesterday = Clock.fixed(Instant.now().minusSeconds(86_400), ZoneOffset.UTC);
        String expired = new JwtUtils(jwtEncoder, props, yesterday)
                .generateAccessToken(UUID.randomUUID(), "learner@example.com", List.of("USER"), 0);

        mvc.perform(get("/api/v1/categories").header(HttpHeaders.AUTHORIZATION, "Bearer " + expired))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void theOtherCourseRoutesAreNotOpenedByTheCatalogRule() throws Exception {
        // Two segments after /courses, and a non-GET method on a public path: both still need a token.
        mvc.perform(get("/api/v1/courses/java-basics/sections")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/courses").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void onlyGetIsOpenOnThePublicCatalogPaths() throws Exception {
        // The rule is bound to HttpMethod.GET: writes (and HEAD/OPTIONS) on the same paths still need a token.
        mvc.perform(put("/api/v1/courses/java-basics").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/v1/courses/java-basics").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/courses/java-basics")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/categories").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(head("/api/v1/courses")).andExpect(status().isUnauthorized());
    }

    @Test
    void aTrailingSlashDoesNotOpenAPublicCatalogPath() throws Exception {
        mvc.perform(get("/api/v1/courses/")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/courses/java-basics/")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/categories/")).andExpect(status().isUnauthorized());
    }

    @Test
    void theApiDocumentationIsPublic() throws Exception {
        // No springdoc beans exist in this slice, so the path is simply unmapped: 404 means "not blocked by security".
        mvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isNotFound());
    }

    @Test
    void aTokenWithAStaleVersionIsRevoked() throws Exception {
        UUID userId = UUID.randomUUID();
        when(sessions.find(userId)).thenReturn(Optional.of(new AccountSession(false, 3)));

        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenWithVersion(userId, 2)))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\""))
                .andExpect(content().contentTypeCompatibleWith(PROBLEM))
                .andExpect(jsonPath("$.code").value("TOKEN_REVOKED"))
                .andExpect(jsonPath("$.status").value(401));
        verifyNoInteractions(profileService);
    }

    @Test
    void aTokenWithTheCurrentVersionIsAccepted() throws Exception {
        UUID userId = UUID.randomUUID();
        when(sessions.find(userId)).thenReturn(Optional.of(new AccountSession(false, 3)));
        when(profileService.getProfile(userId)).thenReturn(new ProfileResponse(userId, "NguyenVanA",
                "learner@example.com", "Nguyen Van A", PlatformRole.USER, AccountStatus.ACTIVE,
                Instant.parse("2026-09-30T08:15:00Z")));

        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenWithVersion(userId, 3)))
                .andExpect(status().isOk());
    }

    @Test
    void aTokenOfALockedAccountIsRefusedWithAccountLocked() throws Exception {
        UUID userId = UUID.randomUUID();
        when(sessions.find(userId)).thenReturn(Optional.of(new AccountSession(true, 0)));

        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenWithVersion(userId, 0)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
        verifyNoInteractions(profileService);
    }

    @Test
    void aTokenOfAMissingOrDeletedAccountIsRevoked() throws Exception {
        UUID userId = UUID.randomUUID();
        when(sessions.find(userId)).thenReturn(Optional.empty());

        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenWithVersion(userId, 0)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REVOKED"));
    }

    @Test
    void aTokenWithoutTheVerClaimIsRevoked() throws Exception {
        // A token issued before the claim existed: it never matches, so it cannot outlive the deployment.
        mvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenWithVersion(UUID.randomUUID(), null)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REVOKED"));
    }

    @Test
    void aRevokedTokenStillReachesThePublicPostAuthEndpoints() throws Exception {
        UUID userId = UUID.randomUUID();
        when(sessions.find(userId)).thenReturn(Optional.empty());
        String revoked = tokenWithVersion(userId, 9);

        // 400 on an empty body: validation answered, so neither security nor the account filter stopped it.
        for (String path : new String[] { "login", "refresh", "logout" }) {
            mvc.perform(post("/api/v1/auth/" + path).header(HttpHeaders.AUTHORIZATION, "Bearer " + revoked)
                            .contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(sessions);
    }

    @Test
    void aStaleTokenOnAPublicCatalogRouteIsRefused() throws Exception {
        UUID userId = UUID.randomUUID();
        when(sessions.find(userId)).thenReturn(Optional.of(new AccountSession(false, 1)));
        String stale = tokenWithVersion(userId, 0);

        for (String path : new String[] { "/api/v1/courses", "/api/v1/courses/java-basics", "/api/v1/categories" }) {
            mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + stale))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("TOKEN_REVOKED"));
        }
    }

    @Test
    void aGuestOnAPublicCatalogRouteNeverTriggersTheAccountLookup() throws Exception {
        mvc.perform(get("/api/v1/courses")).andExpect(status().isOk());

        verifyNoInteractions(sessions);
    }

    @Test
    void aFailingLookupIsNotTurnedIntoSuccess() {
        UUID userId = UUID.randomUUID();
        when(sessions.find(userId)).thenThrow(new IllegalStateException("database down"));
        String token = tokenWithVersion(userId, 0);

        // The exception propagates out of the filter chain (a 500 in production); the point is that no 200 comes out.
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> mvc
                .perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)))
                .isInstanceOf(IllegalStateException.class).hasMessage("database down");
        verifyNoInteractions(profileService);
    }

    @Test
    void platformPermissionAuthoritiesAreGrantedAccordingToTheRbacMatrix() throws Exception {
        String userToken = jwtUtils.generateAccessToken(UUID.randomUUID(), "learner@example.com", List.of("USER"), 0);
        String adminToken = jwtUtils.generateAccessToken(UUID.randomUUID(), "admin@example.com", List.of("ADMIN"), 0);

        mvc.perform(get("/api/v1/instructor/course-create-guard")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/category-guard")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/category-guard")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void corsAllowsConfiguredOriginsAndRejectsUnlistedOnes() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/api/v1/courses")
                        .header(HttpHeaders.ORIGIN, "https://app.learnanywhere.test")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://app.learnanywhere.test"));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/api/v1/courses")
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden());
    }
}
